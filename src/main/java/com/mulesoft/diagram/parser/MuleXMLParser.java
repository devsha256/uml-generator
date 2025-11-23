package com.mulesoft.diagram.parser;

import org.dom4j.*;
import org.dom4j.io.SAXReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * XSD-driven parser for MuleSoft XML configurations.
 * Dynamically discovers component metadata from XSD schemas.
 */
public class MuleXMLParser {

    private static final Logger logger = LoggerFactory.getLogger(MuleXMLParser.class);

    private final Map<String, String> nsToSchemaUrl = new ConcurrentHashMap<>();
    private final Map<String, XsdElementDef> elementDefMap = new ConcurrentHashMap<>();
    private final Map<String, Namespace> namespaces = new ConcurrentHashMap<>();
    private final FlowGraph flowGraph;

    public MuleXMLParser() {
        this.flowGraph = new FlowGraph();
    }

    /**
     * Element metadata extracted from XSD
     */
    public static class XsdElementDef {
        public final String name;
        public final String namespace;
        public final List<String> attributes;
        public final Map<String, String> attributesDoc;
        public final List<String> allowedChildren;
        public final String documentation;

        public XsdElementDef(String name, String namespace, List<String> attributes,
                Map<String, String> attrDoc, List<String> allowedChildren, String documentation) {
            this.name = name;
            this.namespace = namespace;
            this.attributes = attributes != null ? attributes : List.of();
            this.attributesDoc = attrDoc != null ? attrDoc : Map.of();
            this.allowedChildren = allowedChildren != null ? allowedChildren : List.of();
            this.documentation = documentation;
        }
    }

    /**
     * Parse all XML files in the source directory
     */
    public FlowGraph parseDirectory(String srcPath) throws IOException {
        Path mulePath = Paths.get(srcPath, "main", "mule");

        if (!Files.exists(mulePath)) {
            throw new IOException("Mule configuration directory not found: " + mulePath);
        }

        logger.info("Parsing Mule configurations from: {}", mulePath);

        // Find all XML files
        List<Path> xmlFiles;
        try (Stream<Path> paths = Files.walk(mulePath)) {
            xmlFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".xml"))
                    .collect(Collectors.toList());
        }

        logger.info("Found {} XML configuration files", xmlFiles.size());

        // First pass: extract all schemas
        xmlFiles.forEach(xmlFile -> {
            try {
                extractSchemaUrls(xmlFile.toFile());
            } catch (Exception e) {
                logger.warn("Failed to extract schemas from {}: {}", xmlFile.getFileName(), e.getMessage());
            }
        });

        // Download and parse XSDs
        // Disabled: XSD metadata is currently unused and external servers are
        // unreliable (502 errors)
        // parseAllSchemas();

        // Second pass: parse XML files with schema knowledge
        xmlFiles.forEach(xmlFile -> parseXMLFile(xmlFile.toFile()));

        return flowGraph;
    }

    /**
     * Extract namespace and XSD URLs from Mule XML
     */
    private void extractSchemaUrls(File muleXml) throws Exception {
        Document doc = new SAXReader().read(muleXml);
        Element root = doc.getRootElement();

        // Register all declared namespaces
        root.declaredNamespaces().forEach(ns -> namespaces.put(ns.getPrefix(), ns));

        // Parse xsi:schemaLocation
        String schemaLocation = root.attributeValue(
                new QName("schemaLocation",
                        new Namespace("xsi", XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI)));

        if (schemaLocation != null) {
            List<String> parts = Arrays.asList(schemaLocation.trim().split("[\\s\\u00A0]+"));
            IntStream.range(0, parts.size() / 2)
                    .forEach(i -> nsToSchemaUrl.put(parts.get(2 * i), parts.get(2 * i + 1)));
        }

        logger.debug("Extracted {} namespace schemas", nsToSchemaUrl.size());
    }

    /**
     * Download and parse all XSD schemas
     */
    private void parseAllSchemas() {
        nsToSchemaUrl.entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isBlank())
                .forEach(e -> {
                    try (InputStream is = new URL(e.getValue()).openStream()) {
                        analyzeXsd(is, e.getKey());
                        logger.debug("Parsed XSD for namespace: {}", e.getKey());
                    } catch (Exception ex) {
                        logger.warn("Could not process XSD for {}: {}", e.getKey(), ex.getMessage());
                    }
                });

        logger.info("Parsed {} XSD schemas, discovered {} elements",
                nsToSchemaUrl.size(), elementDefMap.size());
    }

    /**
     * Parse XSD to extract element definitions
     */
    private void analyzeXsd(InputStream xsd, String ns) throws Exception {
        var dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        var schemaDoc = dbf.newDocumentBuilder().parse(xsd);

        var elements = schemaDoc.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "element");
        IntStream.range(0, elements.getLength())
                .mapToObj(i -> (org.w3c.dom.Element) elements.item(i))
                .map(elm -> parseXsdElement(elm, ns))
                .filter(Objects::nonNull)
                .forEach(def -> elementDefMap.put(ns + ":" + def.name, def));
    }

    /**
     * Parse individual XSD element definition
     */
    private XsdElementDef parseXsdElement(org.w3c.dom.Element elm, String ns) {
        String ename = elm.getAttribute("name");
        if (ename == null || ename.isEmpty())
            return null;

        // Extract documentation
        String doc = Optional.ofNullable(elm.getElementsByTagNameNS(
                XMLConstants.W3C_XML_SCHEMA_NS_URI, "documentation"))
                .filter(dl -> dl.getLength() > 0)
                .map(dl -> dl.item(0).getTextContent().strip())
                .orElse(null);

        List<String> attributes = new ArrayList<>();
        Map<String, String> attrDoc = new HashMap<>();
        List<String> allowedChildren = new ArrayList<>();

        // Parse complexType for attributes and children
        var cts = elm.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "complexType");
        IntStream.range(0, cts.getLength())
                .mapToObj(j -> (org.w3c.dom.Element) cts.item(j))
                .forEach(ct -> {
                    // Extract attributes
                    extractAttributes(ct, attributes, attrDoc);
                    // Extract allowed children
                    extractAllowedChildren(ct, allowedChildren);
                });

        return new XsdElementDef(ename, ns, attributes, attrDoc, allowedChildren, doc);
    }

    /**
     * Extract attributes from complexType
     */
    private void extractAttributes(org.w3c.dom.Element ct, List<String> attributes, Map<String, String> attrDoc) {
        var att = ct.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "attribute");
        IntStream.range(0, att.getLength())
                .mapToObj(k -> (org.w3c.dom.Element) att.item(k))
                .forEach(attr -> {
                    String aname = attr.getAttribute("name");
                    if (aname != null && !aname.isBlank()) {
                        attributes.add(aname);
                        String adoc = Optional.ofNullable(attr.getElementsByTagNameNS(
                                XMLConstants.W3C_XML_SCHEMA_NS_URI, "documentation"))
                                .filter(adl -> adl.getLength() > 0)
                                .map(adl -> adl.item(0).getTextContent().strip())
                                .orElse(null);
                        if (adoc != null)
                            attrDoc.put(aname, adoc);
                    }
                });
    }

    /**
     * Extract allowed child elements from sequences
     */
    private void extractAllowedChildren(org.w3c.dom.Element ct, List<String> allowedChildren) {
        var seq = ct.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "sequence");
        IntStream.range(0, seq.getLength())
                .mapToObj(m -> (org.w3c.dom.Element) seq.item(m))
                .flatMap(sqc -> {
                    var kids = sqc.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "element");
                    return IntStream.range(0, kids.getLength())
                            .mapToObj(n -> ((org.w3c.dom.Element) kids.item(n)).getAttribute("ref"));
                })
                .filter(childName -> childName != null && !childName.isBlank())
                .forEach(allowedChildren::add);
    }

    /**
     * Parse a single XML file
     */
    private void parseXMLFile(File xmlFile) {
        try {
            logger.debug("Parsing file: {}", xmlFile.getName());

            SAXReader reader = new SAXReader();
            Document document = reader.read(xmlFile);
            Element root = document.getRootElement();

            // Register namespaces from this file
            registerNamespaces(root);

            // Parse flows
            root.elements().stream()
                    .filter(e -> "flow".equals(e.getName()))
                    .forEach(flowElement -> {
                        FlowNode flow = parseElement(flowElement);
                        flowGraph.addFlow(flow.getAttribute("name"), flow);
                    });

            // Parse sub-flows
            root.elements().stream()
                    .filter(e -> "sub-flow".equals(e.getName()))
                    .forEach(subFlowElement -> {
                        FlowNode subFlow = parseElement(subFlowElement);
                        flowGraph.addSubFlow(subFlow.getAttribute("name"), subFlow);
                    });

            // Parse configurations
            root.elements().stream()
                    .filter(e -> e.getName().endsWith("-config"))
                    .forEach(configElement -> {
                        FlowNode config = parseElement(configElement);
                        String configName = config.getAttribute("name");
                        if (configName != null) {
                            flowGraph.addConfiguration(configName, config);
                        }
                    });

        } catch (DocumentException e) {
            logger.error("Error parsing XML file: {}", xmlFile.getName(), e);
        }
    }

    /**
     * Register namespaces from root element
     */
    private void registerNamespaces(Element root) {
        root.declaredNamespaces().forEach(ns -> namespaces.putIfAbsent(ns.getPrefix(), ns));
    }

    /**
     * Generic element parser using XSD metadata
     */
    private FlowNode parseElement(Element element) {
        String elementName = element.getName();
        String namespaceUri = element.getNamespaceURI();
        String prefix = element.getNamespacePrefix();

        // Generate unique ID
        String id = elementName + "-" + System.nanoTime();

        // Look up element definition from XSD
        Optional<XsdElementDef> elementDef = Optional.ofNullable(
                elementDefMap.get(namespaceUri + ":" + elementName));

        // Build the node
        FlowNode.Builder builder = new FlowNode.Builder(id, namespaceUri, elementName);

        // Extract all attributes
        Map<String, String> attrs = new HashMap<>();
        element.attributes().forEach(attr -> {
            Attribute attribute = (Attribute) attr;
            String attrName = attribute.getQualifiedName();
            attrs.put(attrName, attribute.getValue());
        });
        builder.attributes(attrs);

        // Set name from name attribute
        String name = element.attributeValue("name");
        if (name != null) {
            builder.name(name);
        }

        // Add documentation from XSD if available
        elementDef.ifPresent(def -> {
            if (def.documentation != null) {
                builder.documentation(def.documentation);
            }
            builder.metadata("xsd-attributes", String.join(", ", def.attributes));
            builder.metadata("xsd-children", String.join(", ", def.allowedChildren));
        });

        FlowNode node = builder.build();

        // Recursively parse children
        element.elements().forEach(childElement -> {
            FlowNode child = parseElement((Element) childElement);
            node.addChild(child);
        });

        logger.debug("  Parsed element: {}:{} with {} children",
                prefix, elementName, node.getChildren().size());

        return node;
    }

    /**
     * Look up element definition from XSD
     */
    public Optional<XsdElementDef> describeElement(String namespace, String elementName) {
        return Optional.ofNullable(elementDefMap.get(namespace + ":" + elementName));
    }

    /**
     * Set entry point by flow name
     */
    public void setEntryPoint(String flowName) {
        flowGraph.setEntryPointByName(flowName);
        flowGraph.getEntryPoint().ifPresentOrElse(
                entry -> logger.info("Set entry point to flow: {}", flowName),
                () -> logger.warn("Entry point flow not found: {}", flowName));
    }

    public FlowGraph getFlowGraph() {
        return flowGraph;
    }

    public Map<String, XsdElementDef> getElementDefinitions() {
        return Collections.unmodifiableMap(elementDefMap);
    }
}
