package com.worthmeter.backend.treasury;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

@Component
final class TreasuryYieldParser {
    private static final String ATOM = "http://www.w3.org/2005/Atom";
    private static final String DATA = "http://schemas.microsoft.com/ado/2007/08/dataservices";
    private static final String META = DATA + "/metadata";

    Optional<Observation> latest(byte[] xml, int year, LocalDate asOf) {
        Element feed = parse(xml);
        if (!ATOM.equals(feed.getNamespaceURI()) || !"feed".equals(feed.getLocalName())) {
            throw new TreasuryYieldException("Expected a Treasury Atom feed.");
        }

        var rates = new TreeMap<LocalDate, List<BigDecimal>>();
        var entries = feed.getElementsByTagNameNS(ATOM, "entry");
        for (int i = 0; i < entries.getLength(); i++) {
            Element entry = (Element) entries.item(i);
            Element properties = child(child(entry, ATOM, "content"), META, "properties");
            if (properties == null) {
                throw new TreasuryYieldException("Treasury entry is missing its properties.");
            }
            LocalDate date = observationDate(child(properties, DATA, "NEW_DATE"));
            if (date.getYear() != year) {
                throw new TreasuryYieldException("Treasury observation is outside the requested year.");
            }
            Element value = child(properties, DATA, "BC_10YEAR");
            if (date.isAfter(asOf) || value == null || "true".equals(value.getAttributeNS(META, "null"))
                    || "1".equals(value.getAttributeNS(META, "null"))) {
                continue;
            }
            try {
                BigDecimal rate = new BigDecimal(value.getTextContent().strip());
                rates.computeIfAbsent(date, key -> new ArrayList<>()).add(rate);
            } catch (NumberFormatException e) {
                throw new TreasuryYieldException("Invalid Treasury 10-year yield.", e);
            }
        }
        var latest = rates.lastEntry();
        if (latest == null) {
            return Optional.empty();
        }
        BigDecimal rate = latest.getValue().getFirst();
        if (latest.getValue().stream().anyMatch(value -> value.compareTo(rate) != 0)) {
            throw new TreasuryYieldException("Conflicting Treasury yields on the latest observation date.");
        }
        return Optional.of(new Observation(latest.getKey(), rate));
    }

    private static Element parse(byte[] xml) {
        try {
            var factory = DocumentBuilderFactory.newDefaultNSInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            return builder.parse(new ByteArrayInputStream(xml)).getDocumentElement();
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new TreasuryYieldException("Could not parse Treasury XML.", e);
        }
    }

    private static Element child(Element parent, String namespace, String name) {
        if (parent == null) {
            return null;
        }
        Element match = null;
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && namespace.equals(element.getNamespaceURI())
                    && name.equals(element.getLocalName())) {
                if (match != null) {
                    throw new TreasuryYieldException("Treasury XML repeats " + name + " in an entry.");
                }
                match = element;
            }
        }
        return match;
    }

    private static LocalDate observationDate(Element value) {
        if (value == null) {
            throw new TreasuryYieldException("Treasury entry is missing its observation date.");
        }
        try {
            return LocalDateTime.parse(value.getTextContent().strip()).toLocalDate();
        } catch (DateTimeParseException e) {
            throw new TreasuryYieldException("Invalid Treasury observation date.", e);
        }
    }

    record Observation(LocalDate date, BigDecimal ratePercent) {}
}
