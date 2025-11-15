package com.mulesoft.diagram.parser;

import org.dom4j.Document;
import org.dom4j.DocumentException;
import org.dom4j.Element;
import org.dom4j.Namespace;
import org.dom4j.QName;
import org.dom4j.io.SAXReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Parses MuleSoft XML configuration files and builds a flow graph.
 * Supports flows, sub-flows, choices, error handlers, and various Mule components.
 */
public class MuleXMLParser {
    
    private static final Logger logger = LoggerFactory.getLogger(MuleXMLParser.class);
    
    private static final String MULE_NAMESPACE = "http://www.mulesoft.org/schema/mule/core";
    private static final String HTTP_NAMESPACE = "http://www.mulesoft.org/schema/mule/http";
    private static final String EE_NAMESPACE = "http://www.mulesoft.org/schema/mule/ee/core";
    
    private FlowGraph flowGraph;
    private Map<String, Namespace> namespaces;
    
    public MuleXMLParser() {
        this.flowGraph = new FlowGraph();
        this.namespaces = new HashMap<>();
    }
    
    /**
     * Parses all XML files in the given source directory.
     * 
     * @param srcPath Path to the src/main/mule directory
     * @return FlowGraph containing all parsed flows
     * @throws IOException if directory cannot be read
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
        
        // Parse each XML file
        for (Path xmlFile : xmlFiles) {
            parseXMLFile(xmlFile.toFile());
        }
        
        return flowGraph;
    }
    
    /**
     * Parses a single MuleSoft XML configuration file.
     * 
     * @param xmlFile The XML file to parse
     */
    private void parseXMLFile(File xmlFile) {
        try {
            logger.debug("Parsing file: {}", xmlFile.getName());
            
            SAXReader reader = new SAXReader();
            Document document = reader.read(xmlFile);
            Element root = document.getRootElement();
            
            // Register namespaces
            registerNamespaces(root);
            
            // Parse flows
            List<Element> flows = root.elements(new QName("flow", getNamespace("mule")));
            for (Element flowElement : flows) {
                FlowNode flow = parseFlow(flowElement);
                flowGraph.addFlow(flow.getName(), flow);
            }
            
            // Parse sub-flows
            List<Element> subFlows = root.elements(new QName("sub-flow", getNamespace("mule")));
            for (Element subFlowElement : subFlows) {
                FlowNode subFlow = parseSubFlow(subFlowElement);
                flowGraph.addSubFlow(subFlow.getName(), subFlow);
            }
            
        } catch (DocumentException e) {
            logger.error("Error parsing XML file: {}", xmlFile.getName(), e);
        }
    }
    
    /**
     * Registers XML namespaces from the root element.
     */
    private void registerNamespaces(Element root) {
        List<Namespace> declaredNamespaces = root.declaredNamespaces();
        for (Namespace ns : declaredNamespaces) {
            namespaces.put(ns.getPrefix(), ns);
        }
        
        // Ensure core mule namespace is registered
        if (!namespaces.containsKey("mule")) {
            namespaces.put("mule", new Namespace("mule", MULE_NAMESPACE));
        }
    }
    
    /**
     * Gets a namespace by prefix, with fallback to core Mule namespace.
     */
    private Namespace getNamespace(String prefix) {
        return namespaces.getOrDefault(prefix, new Namespace("", MULE_NAMESPACE));
    }
    
    /**
     * Parses a flow element.
     */
    private FlowNode parseFlow(Element flowElement) {
        String flowName = flowElement.attributeValue("name");
        String docName = flowElement.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode flowNode = new FlowNode(flowName, flowName, FlowNode.NodeType.FLOW);
        flowNode.setDocName(docName != null ? docName : flowName);
        
        logger.debug("Parsing flow: {}", flowName);
        
        // Parse child components
        parseComponents(flowElement, flowNode);
        
        return flowNode;
    }
    
    /**
     * Parses a sub-flow element.
     */
    private FlowNode parseSubFlow(Element subFlowElement) {
        String subFlowName = subFlowElement.attributeValue("name");
        String docName = subFlowElement.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode subFlowNode = new FlowNode(subFlowName, subFlowName, FlowNode.NodeType.SUB_FLOW);
        subFlowNode.setDocName(docName != null ? docName : subFlowName);
        
        logger.debug("Parsing sub-flow: {}", subFlowName);
        
        // Parse child components
        parseComponents(subFlowElement, subFlowNode);
        
        return subFlowNode;
    }
    
    /**
     * Parses all child components of a flow or sub-flow.
     */
    private void parseComponents(Element parentElement, FlowNode parentNode) {
        Iterator<Element> elementIterator = parentElement.elementIterator();
        
        while (elementIterator.hasNext()) {
            Element element = elementIterator.next();
            String elementName = element.getName();
            
            FlowNode componentNode = null;
            
            switch (elementName) {
                case "flow-ref":
                    componentNode = parseFlowRef(element);
                    break;
                case "choice":
                    componentNode = parseChoice(element);
                    break;
                case "set-payload":
                    componentNode = parseSetPayload(element);
                    break;
                case "logger":
                    componentNode = parseLogger(element);
                    break;
                case "transform":
                    componentNode = parseTransform(element);
                    break;
                case "error-handler":
                    componentNode = parseErrorHandler(element);
                    break;
                case "for-each":
                    componentNode = parseForEach(element);
                    break;
                case "scatter-gather":
                    componentNode = parseScatterGather(element);
                    break;
                case "async":
                    componentNode = parseAsync(element);
                    break;
                case "try":
                    componentNode = parseTry(element);
                    break;
                default:
                    // Check for HTTP and other namespace-specific components
                    if (element.getNamespacePrefix().equals("http")) {
                        componentNode = parseHTTPComponent(element);
                    } else if (element.getNamespacePrefix().equals("ee")) {
                        componentNode = parseEEComponent(element);
                    } else if (elementName.equals("listener") || elementName.equals("request")) {
                        componentNode = parseHTTPComponent(element);
                    } else {
                        // Generic component handling
                        componentNode = parseGenericComponent(element);
                    }
                    break;
            }
            
            if (componentNode != null) {
                parentNode.addChild(componentNode);
            }
        }
    }
    
    /**
     * Parses a flow-ref component.
     */
    private FlowNode parseFlowRef(Element element) {
        String refName = element.attributeValue("name");
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("flow-ref-" + refName, refName, FlowNode.NodeType.FLOW_REF);
        node.setDocName(docName != null ? docName : "Call " + refName);
        node.setTargetFlowRef(refName);
        
        logger.debug("  Found flow-ref: {}", refName);
        
        return node;
    }
    
    /**
     * Parses a choice router component.
     */
    private FlowNode parseChoice(Element element) {
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode choiceNode = new FlowNode("choice-" + System.nanoTime(), "Choice Router", FlowNode.NodeType.CHOICE);
        choiceNode.setDocName(docName != null ? docName : "Choice Router");
        
        logger.debug("  Found choice router");
        
        // Parse when conditions
        List<Element> whenElements = element.elements("when");
        for (Element whenElement : whenElements) {
            FlowNode whenNode = parseWhen(whenElement);
            choiceNode.addChild(whenNode);
        }
        
        // Parse otherwise
        Element otherwiseElement = element.element("otherwise");
        if (otherwiseElement != null) {
            FlowNode otherwiseNode = parseOtherwise(otherwiseElement);
            choiceNode.addChild(otherwiseNode);
        }
        
        return choiceNode;
    }
    
    /**
     * Parses a when condition within a choice.
     */
    private FlowNode parseWhen(Element element) {
        String expression = element.attributeValue("expression");
        
        FlowNode whenNode = new FlowNode("when-" + System.nanoTime(), "When", FlowNode.NodeType.WHEN);
        whenNode.setExpression(expression);
        
        logger.debug("    Found when condition: {}", expression);
        
        // Parse components within when
        parseComponents(element, whenNode);
        
        return whenNode;
    }
    
    /**
     * Parses the otherwise branch of a choice.
     */
    private FlowNode parseOtherwise(Element element) {
        FlowNode otherwiseNode = new FlowNode("otherwise-" + System.nanoTime(), "Otherwise", FlowNode.NodeType.OTHERWISE);
        
        logger.debug("    Found otherwise branch");
        
        // Parse components within otherwise
        parseComponents(element, otherwiseNode);
        
        return otherwiseNode;
    }
    
    /**
     * Parses a set-payload component.
     */
    private FlowNode parseSetPayload(Element element) {
        String value = element.attributeValue("value");
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("set-payload-" + System.nanoTime(), "Set Payload", FlowNode.NodeType.SET_PAYLOAD);
        node.setDocName(docName != null ? docName : "Set Payload");
        node.setExpression(value);
        
        logger.debug("  Found set-payload");
        
        return node;
    }
    
    /**
     * Parses a logger component.
     */
    private FlowNode parseLogger(Element element) {
        String message = element.attributeValue("message");
        String level = element.attributeValue("level");
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("logger-" + System.nanoTime(), "Logger", FlowNode.NodeType.LOGGER);
        node.setDocName(docName != null ? docName : "Logger (" + (level != null ? level : "INFO") + ")");
        node.setExpression(message);
        
        logger.debug("  Found logger");
        
        return node;
    }
    
    /**
     * Parses a transform component (DataWeave).
     */
    private FlowNode parseTransform(Element element) {
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("transform-" + System.nanoTime(), "Transform Message", FlowNode.NodeType.TRANSFORM);
        node.setDocName(docName != null ? docName : "Transform Message");
        
        logger.debug("  Found transform");
        
        return node;
    }
    
    /**
     * Parses an error-handler component.
     */
    private FlowNode parseErrorHandler(Element element) {
        FlowNode errorHandlerNode = new FlowNode("error-handler-" + System.nanoTime(), "Error Handler", FlowNode.NodeType.ERROR_HANDLER);
        
        logger.debug("  Found error-handler");
        
        // Parse on-error-continue
        List<Element> onErrorContinue = element.elements("on-error-continue");
        for (Element errorElement : onErrorContinue) {
            FlowNode errorNode = parseOnErrorContinue(errorElement);
            errorHandlerNode.addChild(errorNode);
        }
        
        // Parse on-error-propagate
        List<Element> onErrorPropagate = element.elements("on-error-propagate");
        for (Element errorElement : onErrorPropagate) {
            FlowNode errorNode = parseOnErrorPropagate(errorElement);
            errorHandlerNode.addChild(errorNode);
        }
        
        return errorHandlerNode;
    }
    
    /**
     * Parses on-error-continue.
     */
    private FlowNode parseOnErrorContinue(Element element) {
        String type = element.attributeValue("type");
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("on-error-continue-" + System.nanoTime(), "On Error Continue", FlowNode.NodeType.ON_ERROR_CONTINUE);
        node.setDocName(docName != null ? docName : "On Error Continue");
        node.setExpression(type);
        
        logger.debug("    Found on-error-continue: {}", type);
        
        parseComponents(element, node);
        
        return node;
    }
    
    /**
     * Parses on-error-propagate.
     */
    private FlowNode parseOnErrorPropagate(Element element) {
        String type = element.attributeValue("type");
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("on-error-propagate-" + System.nanoTime(), "On Error Propagate", FlowNode.NodeType.ON_ERROR_PROPAGATE);
        node.setDocName(docName != null ? docName : "On Error Propagate");
        node.setExpression(type);
        
        logger.debug("    Found on-error-propagate: {}", type);
        
        parseComponents(element, node);
        
        return node;
    }
    
    /**
     * Parses for-each scope.
     */
    private FlowNode parseForEach(Element element) {
        String collection = element.attributeValue("collection");
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("for-each-" + System.nanoTime(), "For Each", FlowNode.NodeType.FOR_EACH);
        node.setDocName(docName != null ? docName : "For Each");
        node.setExpression(collection);
        
        logger.debug("  Found for-each");
        
        parseComponents(element, node);
        
        return node;
    }
    
    /**
     * Parses scatter-gather.
     */
    private FlowNode parseScatterGather(Element element) {
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("scatter-gather-" + System.nanoTime(), "Scatter-Gather", FlowNode.NodeType.SCATTER_GATHER);
        node.setDocName(docName != null ? docName : "Scatter-Gather");
        
        logger.debug("  Found scatter-gather");
        
        parseComponents(element, node);
        
        return node;
    }
    
    /**
     * Parses async scope.
     */
    private FlowNode parseAsync(Element element) {
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("async-" + System.nanoTime(), "Async", FlowNode.NodeType.ASYNC);
        node.setDocName(docName != null ? docName : "Async");
        
        logger.debug("  Found async");
        
        parseComponents(element, node);
        
        return node;
    }
    
    /**
     * Parses try scope.
     */
    private FlowNode parseTry(Element element) {
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("try-" + System.nanoTime(), "Try", FlowNode.NodeType.TRY);
        node.setDocName(docName != null ? docName : "Try");
        
        logger.debug("  Found try");
        
        parseComponents(element, node);
        
        return node;
    }
    
    /**
     * Parses HTTP components (listener, request).
     */
    private FlowNode parseHTTPComponent(Element element) {
        String elementName = element.getName();
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode.NodeType nodeType = elementName.equals("listener") ? 
                FlowNode.NodeType.HTTP_LISTENER : FlowNode.NodeType.HTTP_REQUEST;
        
        FlowNode node = new FlowNode("http-" + elementName + "-" + System.nanoTime(), 
                elementName.equals("listener") ? "HTTP Listener" : "HTTP Request", 
                nodeType);
        node.setDocName(docName != null ? docName : node.getName());
        
        String path = element.attributeValue("path");
        String method = element.attributeValue("method");
        if (path != null || method != null) {
            node.setExpression((method != null ? method + " " : "") + (path != null ? path : ""));
        }
        
        logger.debug("  Found HTTP {}", elementName);
        
        return node;
    }
    
    /**
     * Parses EE (Enterprise Edition) components.
     */
    private FlowNode parseEEComponent(Element element) {
        String elementName = element.getName();
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        FlowNode node = new FlowNode("ee-" + elementName + "-" + System.nanoTime(), 
                "EE: " + elementName, 
                FlowNode.NodeType.TRANSFORM);
        node.setDocName(docName != null ? docName : node.getName());
        
        logger.debug("  Found EE component: {}", elementName);
        
        return node;
    }
    
    /**
     * Parses generic/unknown components.
     */
    private FlowNode parseGenericComponent(Element element) {
        String elementName = element.getName();
        String prefix = element.getNamespacePrefix();
        String docName = element.attributeValue(new QName("name", new Namespace("doc", "http://www.mulesoft.org/schema/mule/documentation")));
        
        String displayName = (prefix != null && !prefix.isEmpty() ? prefix + ":" : "") + elementName;
        
        FlowNode node = new FlowNode("component-" + System.nanoTime(), displayName, FlowNode.NodeType.UNKNOWN);
        node.setDocName(docName != null ? docName : displayName);
        
        logger.debug("  Found component: {}", displayName);
        
        return node;
    }
    
    /**
     * Sets the entry point flow by name.
     */
    public void setEntryPoint(String flowName) {
        FlowNode entryFlow = flowGraph.getFlowOrSubFlow(flowName);
        if (entryFlow != null) {
            flowGraph.setEntryPoint(entryFlow);
            logger.info("Set entry point to flow: {}", flowName);
        } else {
            logger.warn("Entry point flow not found: {}", flowName);
        }
    }
    
    public FlowGraph getFlowGraph() {
        return flowGraph;
    }
}
