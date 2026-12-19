package com.lakeapps.worthmeter.service;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// Only combine common classes whose economic rights have been reviewed.
// The class identifiers come from the SEC filing, never from the number of tickers.
final class SecShareClasses {
    static final int META = 1326801;
    static final int ALPHABET = 1652044;
    private static final String XBRL = "http://www.xbrl.org/2003/instance";
    private static final String DIM = "http://xbrl.org/2006/xbrldi";

    private SecShareClasses() {}

    static boolean reviewed(int cik) {
        return cik == META || cik == ALPHABET;
    }

    static boolean supports(int cik, String ticker) {
        return switch (cik) {
            case META -> "META".equalsIgnoreCase(ticker);
            case ALPHABET -> "GOOG".equalsIgnoreCase(ticker)
                    || "GOOGL".equalsIgnoreCase(ticker);
            default -> false;
        };
    }

    record Counts(LocalDate date, Map<String, BigDecimal> byClass, boolean preferredDetected) {
        BigDecimal total() {
            return byClass.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    static Optional<Counts> read(String xml, int cik, LocalDate periodEnd,
                                 LocalDate filed) throws IOException {
        if (!reviewed(cik)) return Optional.empty();
        try {
            Document doc = parse(xml);
            Map<String, Element> contexts = index(doc, "context");
            Map<String, Element> units = index(doc, "unit");
            Map<String, BigDecimal> counts = new HashMap<>();
            LocalDate asOf = null;
            NodeList shares = doc.getElementsByTagNameNS("*", "EntityCommonStockSharesOutstanding");

            for (int i = 0; i < shares.getLength(); i++) {
                Element fact = (Element) shares.item(i);
                if (!isDei(fact)) continue;
                Element context = contexts.get(fact.getAttribute("contextRef"));
                Element unit = units.get(fact.getAttribute("unitRef"));
                if (context == null || unit == null || !isShares(unit)) return Optional.empty();

                String identifier = only(context, XBRL, "identifier").getTextContent().trim();
                if (Integer.parseInt(identifier) != cik) return Optional.empty();
                LocalDate date = LocalDate.parse(only(context, XBRL, "instant").getTextContent().trim());
                if (date.isBefore(periodEnd) || date.isAfter(filed)
                        || (asOf != null && !date.equals(asOf))) return Optional.empty();
                asOf = date;

                Element member = only(context, DIM, "explicitMember");
                if (!local(member.getAttribute("dimension")).equals("StatementClassOfStockAxis")
                        || context.getElementsByTagNameNS(DIM, "typedMember").getLength() != 0) {
                    return Optional.empty();
                }
                String name = switch (local(member.getTextContent().trim())) {
                    case "CommonClassAMember" -> "A";
                    case "CommonClassBMember" -> "B";
                    case "CommonClassCMember", "CapitalClassCMember" -> "C";
                    default -> "";
                };
                // EDGAR's extracted XML already includes the original inline scale.
                BigDecimal value = new BigDecimal(fact.getTextContent().trim());
                if (name.isEmpty() || value.signum() <= 0
                        || value.stripTrailingZeros().scale() > 0) return Optional.empty();
                BigDecimal previous = counts.putIfAbsent(name, value);
                if (previous != null && previous.compareTo(value) != 0) return Optional.empty();
            }

            Set<String> expected = cik == META ? Set.of("A", "B") : Set.of("A", "B", "C");
            if (!counts.keySet().equals(expected)) return Optional.empty();
            return Optional.of(new Counts(asOf, Map.copyOf(counts), preferredDetected(doc)));
        } catch (IllegalArgumentException | DateTimeParseException e) {
            return Optional.empty();
        }
    }

    // Check securities on the current cover page, including depositary shares.
    private static boolean preferredDetected(Document doc) {
        for (String tag : Set.of("Security12bTitle", "TradingSymbol")) {
            NodeList entries = doc.getElementsByTagNameNS("*", tag);
            for (int i = 0; i < entries.getLength(); i++) {
                Element entry = (Element) entries.item(i);
                if (!isDei(entry)) continue;
                String text = entry.getTextContent().trim().toUpperCase(java.util.Locale.ROOT);
                if (text.contains("PREFERRED") || text.equals("GOOGM") || text.equals("GOOGN")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isDei(Element fact) {
        String ns = fact.getNamespaceURI();
        return ns != null && (ns.startsWith("http://xbrl.sec.gov/dei/")
                || ns.startsWith("https://xbrl.sec.gov/dei/"));
    }

    private static String local(String qName) {
        return qName.substring(qName.indexOf(':') + 1);
    }

    private static boolean isShares(Element unit) {
        Element measure = only(unit, XBRL, "measure");
        String value = measure.getTextContent().trim();
        String prefix = value.contains(":") ? value.substring(0, value.indexOf(':')) : null;
        return "shares".equals(local(value)) && XBRL.equals(measure.lookupNamespaceURI(prefix));
    }

    private static Element only(Element parent, String namespace, String tag) {
        NodeList matches = parent.getElementsByTagNameNS(namespace, tag);
        if (matches.getLength() != 1) throw new IllegalArgumentException("Ambiguous " + tag);
        return (Element) matches.item(0);
    }

    private static Map<String, Element> index(Document doc, String tag) {
        Map<String, Element> result = new HashMap<>();
        NodeList elements = doc.getElementsByTagNameNS(XBRL, tag);
        for (int i = 0; i < elements.getLength(); i++) {
            Element element = (Element) elements.item(i);
            String id = element.getAttribute("id");
            if (id.isBlank() || result.putIfAbsent(id, element) != null) {
                throw new IllegalArgumentException("Missing or duplicate " + tag);
            }
        }
        return result;
    }

    private static Document parse(String xml) throws IOException {
        try {
            var factory = DocumentBuilderFactory.newDefaultNSInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (SAXException | ParserConfigurationException e) {
            throw new IOException("Unable to read SEC filing XML", e);
        }
    }
}
