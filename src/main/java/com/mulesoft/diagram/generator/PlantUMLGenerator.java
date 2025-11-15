package com.mulesoft.diagram.generator;

import com.mulesoft.diagram.parser.FlowGraph;
import com.mulesoft.diagram.parser.FlowNode;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/**
 * Generates PlantUML activity diagrams from MuleSoft flow graphs.
 * Supports flows, choices, error handlers, and various Mule components.
 */
public class PlantUMLGenerator {
    
    private static final Logger logger = LoggerFactory.getLogger(PlantUMLGenerator.class);
    
    private StringBuilder plantUML;
    private Set<String> processedFlows;
    private int indentLevel;
    private static final String INDENT = "  ";
    
    public PlantUMLGenerator() {
        this.plantUML = new StringBuilder();
        this.processedFlows = new HashSet<>();
        this.indentLevel = 0;
    }
    
    /**
     * Generates PlantUML diagram from flow graph starting at entry point.
     * 
     * @param flowGraph The flow graph to convert
     * @return PlantUML text content
     */
    public String generate(FlowGraph flowGraph) {
        logger.info("Generating PlantUML diagram...");
        
        plantUML = new StringBuilder();
        processedFlows = new HashSet<>();
        indentLevel = 0;
        
        // Start PlantUML diagram
        appendLine("@startuml");
        appendLine("");
        
        // Add styling
        addStyling();
        
        appendLine("start");
        appendLine("");
        
        FlowNode entryPoint = flowGraph.getEntryPoint();
        if (entryPoint != null) {
            processFlow(entryPoint, flowGraph);
        } else {
            logger.warn("No entry point defined, generating diagram for all flows");
            // Generate for all flows if no entry point
            for (FlowNode flow : flowGraph.getFlows().values()) {
                processFlow(flow, flowGraph);
            }
        }
        
        appendLine("");
        appendLine("stop");
        appendLine("");
        appendLine("@enduml");
        
        logger.info("PlantUML diagram generation complete");
        
        return plantUML.toString();
    }
    
    /**
     * Adds styling to the PlantUML diagram.
     */
    private void addStyling() {
        appendLine("skinparam activity {");
        appendLine("  BackgroundColor<<Choice>> LightYellow");
        appendLine("  BackgroundColor<<Error>> LightCoral");
        appendLine("  BackgroundColor<<Transform>> LightBlue");
        appendLine("  BackgroundColor<<HTTP>> LightGreen");
        appendLine("  BorderColor Black");
        appendLine("  FontName Arial");
        appendLine("}");
        appendLine("");
        appendLine("skinparam note {");
        appendLine("  BackgroundColor LightGray");
        appendLine("  BorderColor Black");
        appendLine("}");
        appendLine("");
    }
    
    /**
     * Processes a flow node and its children recursively.
     */
    private void processFlow(FlowNode node, FlowGraph flowGraph) {
        if (node == null) {
            return;
        }
        
        String flowKey = node.getName() + "-" + node.getType();
        
        switch (node.getType()) {
            case FLOW:
            case SUB_FLOW:
                processFlowOrSubFlow(node, flowGraph);
                break;
            case FLOW_REF:
                processFlowRef(node, flowGraph);
                break;
            case CHOICE:
                processChoice(node, flowGraph);
                break;
            case SET_PAYLOAD:
                processSetPayload(node);
                break;
            case LOGGER:
                processLogger(node);
                break;
            case TRANSFORM:
                processTransform(node);
                break;
            case HTTP_LISTENER:
                processHTTPListener(node);
                break;
            case HTTP_REQUEST:
                processHTTPRequest(node);
                break;
            case ERROR_HANDLER:
                processErrorHandler(node, flowGraph);
                break;
            case FOR_EACH:
                processForEach(node, flowGraph);
                break;
            case SCATTER_GATHER:
                processScatterGather(node, flowGraph);
                break;
            case ASYNC:
                processAsync(node, flowGraph);
                break;
            case TRY:
                processTry(node, flowGraph);
                break;
            default:
                processGenericComponent(node);
                break;
        }
    }
    
    /**
     * Processes a flow or sub-flow.
     */
    private void processFlowOrSubFlow(FlowNode node, FlowGraph flowGraph) {
        String flowName = node.getName();
        
        // Prevent infinite loops from circular references
        if (processedFlows.contains(flowName)) {
            appendLine("note right: Flow '" + flowName + "' already processed (circular reference)");
            return;
        }
        
        processedFlows.add(flowName);
        
        logger.debug("Processing flow: {}", flowName);
        
        // Add flow header
        if (node.getType() == FlowNode.NodeType.FLOW) {
            appendLine("partition \"" + escapeString(flowName) + "\" {");
        } else {
            appendLine("partition \"" + escapeString(flowName) + " (Sub-flow)\" {");
        }
        
        indentLevel++;
        
        // Process all children
        for (FlowNode child : node.getChildren()) {
            processFlow(child, flowGraph);
        }
        
        indentLevel--;
        appendLine("}");
        appendLine("");
    }
    
    /**
     * Processes a flow-ref (call to another flow).
     */
    private void processFlowRef(FlowNode node, FlowGraph flowGraph) {
        String targetFlowName = node.getTargetFlowRef();
        
        logger.debug("Processing flow-ref: {}", targetFlowName);
        
        appendLine(":" + escapeString(node.getDocName()) + ";");
        
        // Find and process the referenced flow
        FlowNode targetFlow = flowGraph.getFlowOrSubFlow(targetFlowName);
        if (targetFlow != null && !processedFlows.contains(targetFlowName)) {
            appendLine("");
            processFlow(targetFlow, flowGraph);
        } else if (targetFlow == null) {
            appendLine("note right: Referenced flow '" + targetFlowName + "' not found");
        }
    }
    
    /**
     * Processes a choice router.
     */
    private void processChoice(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing choice router");
        
        appendLine(":" + escapeString(node.getDocName()) + " <<Choice>>;");
        
        boolean firstBranch = true;
        FlowNode otherwiseNode = null;
        
        // Process when conditions
        for (FlowNode child : node.getChildren()) {
            if (child.getType() == FlowNode.NodeType.WHEN) {
                if (firstBranch) {
                    String condition = child.getExpression() != null ? 
                            truncateExpression(child.getExpression()) : "condition";
                    appendLine("if (" + escapeString(condition) + "?) then (yes)");
                    firstBranch = false;
                } else {
                    String condition = child.getExpression() != null ? 
                            truncateExpression(child.getExpression()) : "condition";
                    appendLine("elseif (" + escapeString(condition) + "?) then (yes)");
                }
                
                indentLevel++;
                for (FlowNode whenChild : child.getChildren()) {
                    processFlow(whenChild, flowGraph);
                }
                indentLevel--;
                
            } else if (child.getType() == FlowNode.NodeType.OTHERWISE) {
                otherwiseNode = child;
            }
        }
        
        // Process otherwise
        if (otherwiseNode != null) {
            appendLine("else (no)");
            indentLevel++;
            for (FlowNode otherwiseChild : otherwiseNode.getChildren()) {
                processFlow(otherwiseChild, flowGraph);
            }
            indentLevel--;
        } else {
            appendLine("else (no)");
            indentLevel++;
            appendLine(":No action;");
            indentLevel--;
        }
        
        appendLine("endif");
        appendLine("");
    }
    
    /**
     * Processes a set-payload component.
     */
    private void processSetPayload(FlowNode node) {
        logger.debug("Processing set-payload");
        
        String label = node.getDocName();
        if (node.getExpression() != null) {
            label += "\\n" + truncateExpression(node.getExpression());
        }
        
        appendLine(":" + escapeString(label) + ";");
    }
    
    /**
     * Processes a logger component.
     */
    private void processLogger(FlowNode node) {
        logger.debug("Processing logger");
        
        String label = node.getDocName();
        if (node.getExpression() != null) {
            label += "\\n" + truncateExpression(node.getExpression());
        }
        
        appendLine(":" + escapeString(label) + ";");
    }
    
    /**
     * Processes a transform component.
     */
    private void processTransform(FlowNode node) {
        logger.debug("Processing transform");
        
        appendLine(":" + escapeString(node.getDocName()) + " <<Transform>>;");
    }
    
    /**
     * Processes an HTTP listener.
     */
    private void processHTTPListener(FlowNode node) {
        logger.debug("Processing HTTP listener");
        
        String label = node.getDocName();
        if (node.getExpression() != null) {
            label += "\\n" + node.getExpression();
        }
        
        appendLine(":" + escapeString(label) + " <<HTTP>>;");
    }
    
    /**
     * Processes an HTTP request.
     */
    private void processHTTPRequest(FlowNode node) {
        logger.debug("Processing HTTP request");
        
        String label = node.getDocName();
        if (node.getExpression() != null) {
            label += "\\n" + node.getExpression();
        }
        
        appendLine(":" + escapeString(label) + " <<HTTP>>;");
    }
    
    /**
     * Processes an error handler.
     */
    private void processErrorHandler(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing error handler");
        
        appendLine("note right: Error Handler");
        
        for (FlowNode errorChild : node.getChildren()) {
            if (errorChild.getType() == FlowNode.NodeType.ON_ERROR_CONTINUE) {
                appendLine("floating note left: On Error Continue\\n" + 
                        (errorChild.getExpression() != null ? errorChild.getExpression() : "ANY"));
            } else if (errorChild.getType() == FlowNode.NodeType.ON_ERROR_PROPAGATE) {
                appendLine("floating note left: On Error Propagate\\n" + 
                        (errorChild.getExpression() != null ? errorChild.getExpression() : "ANY"));
            }
            
            for (FlowNode handler : errorChild.getChildren()) {
                processFlow(handler, flowGraph);
            }
        }
    }
    
    /**
     * Processes a for-each scope.
     */
    private void processForEach(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing for-each");
        
        String label = "For Each";
        if (node.getExpression() != null) {
            label += "\\n" + truncateExpression(node.getExpression());
        }
        
        appendLine(":" + escapeString(label) + ";");
        appendLine("repeat");
        
        indentLevel++;
        for (FlowNode child : node.getChildren()) {
            processFlow(child, flowGraph);
        }
        indentLevel--;
        
        appendLine("repeat while (more items?)");
    }
    
    /**
     * Processes a scatter-gather.
     */
    private void processScatterGather(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing scatter-gather");
        
        appendLine(":" + escapeString(node.getDocName()) + ";");
        appendLine("fork");
        
        indentLevel++;
        boolean firstRoute = true;
        for (FlowNode child : node.getChildren()) {
            if (!firstRoute) {
                appendLine("fork again");
            }
            processFlow(child, flowGraph);
            firstRoute = false;
        }
        indentLevel--;
        
        appendLine("end fork");
    }
    
    /**
     * Processes an async scope.
     */
    private void processAsync(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing async");
        
        appendLine(":" + escapeString(node.getDocName()) + ";");
        appendLine("fork");
        
        indentLevel++;
        appendLine(":Async Processing;");
        for (FlowNode child : node.getChildren()) {
            processFlow(child, flowGraph);
        }
        indentLevel--;
        
        appendLine("end fork");
    }
    
    /**
     * Processes a try scope.
     */
    private void processTry(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing try");
        
        appendLine(":" + escapeString(node.getDocName()) + ";");
        
        for (FlowNode child : node.getChildren()) {
            processFlow(child, flowGraph);
        }
    }
    
    /**
     * Processes a generic component.
     */
    private void processGenericComponent(FlowNode node) {
        logger.debug("Processing generic component: {}", node.getName());
        
        appendLine(":" + escapeString(node.getDocName()) + ";");
    }
    
    /**
     * Appends a line with proper indentation.
     */
    private void appendLine(String line) {
        for (int i = 0; i < indentLevel; i++) {
            plantUML.append(INDENT);
        }
        plantUML.append(line).append("\n");
    }
    
    /**
     * Escapes special characters for PlantUML.
     */
    private String escapeString(String str) {
        if (str == null) {
            return "";
        }
        return str.replace("\"", "'")
                  .replace("\n", "\\n")
                  .replace("\r", "");
    }
    
    /**
     * Truncates long expressions for readability.
     */
    private String truncateExpression(String expression) {
        if (expression == null) {
            return "";
        }
        
        int maxLength = 50;
        if (expression.length() > maxLength) {
            return expression.substring(0, maxLength) + "...";
        }
        
        return expression;
    }
    
    /**
     * Writes the PlantUML content to a file.
     * 
     * @param outputPath Path to output file
     * @param content PlantUML content
     * @throws IOException if file cannot be written
     */
    public void writeToFile(String outputPath, String content) throws IOException {
        logger.info("Writing PlantUML to file: {}", outputPath);
        
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(outputPath))) {
            writer.write(content);
        }
        
        logger.info("PlantUML file written successfully");
    }
}
