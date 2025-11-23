package com.mulesoft.diagram.generator;

import com.mulesoft.diagram.parser.FlowGraph;
import com.mulesoft.diagram.parser.FlowNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Generates PlantUML activity diagrams from MuleSoft flow graphs.
 * Uses XSD metadata for intelligent diagram generation.
 */
public class PlantUMLGenerator {

    private static final Logger logger = LoggerFactory.getLogger(PlantUMLGenerator.class);

    private StringBuilder plantUML;
    private Set<String> processedFlows;
    private int indentLevel;
    private static final String INDENT = "  ";

    // Component type categorization for styling
    private static final Set<String> ROUTER_TYPES = Set.of("choice", "round-robin", "first-successful", "router");
    private static final Set<String> SCOPE_TYPES = Set.of("async", "for-each", "try", "scatter-gather",
            "parallel-foreach");
    private static final Set<String> TRANSFORM_TYPES = Set.of("transform", "set-payload", "set-variable");
    private static final Set<String> ERROR_TYPES = Set.of("error-handler", "on-error-continue", "on-error-propagate",
            "raise-error");

    public PlantUMLGenerator() {
        this.plantUML = new StringBuilder();
        this.processedFlows = new HashSet<>();
        this.indentLevel = 0;
    }

    /**
     * Generate PlantUML diagram from flow graph
     */
    public String generate(FlowGraph flowGraph) {
        logger.info("Generating PlantUML diagram...");

        plantUML = new StringBuilder();
        processedFlows = new HashSet<>();
        indentLevel = 0;

        appendLine("@startuml");
        appendLine("");
        addStyling();
        appendLine("start");
        appendLine("");

        flowGraph.getEntryPoint().ifPresentOrElse(
                entryPoint -> processNode(entryPoint, flowGraph),
                () -> {
                    logger.warn("No entry point defined, generating for all flows");
                    flowGraph.getFlows().values().forEach(flow -> processNode(flow, flowGraph));
                });

        appendLine("");
        appendLine("stop");
        appendLine("");
        appendLine("@enduml");

        logger.info("PlantUML diagram generation complete");
        return plantUML.toString();
    }

    /**
     * Add PlantUML styling
     */
    private void addStyling() {
        appendLine("skinparam activity {");
        appendLine("  BackgroundColor<<Router>> LightYellow");
        appendLine("  BackgroundColor<<Error>> LightCoral");
        appendLine("  BackgroundColor<<Transform>> LightBlue");
        appendLine("  BackgroundColor<<HTTP>> LightGreen");
        appendLine("  BackgroundColor<<Scope>> LightCyan");
        appendLine("  BackgroundColor<<Database>> LightSalmon");
        appendLine("  BorderColor Black");
        appendLine("  FontName Arial");
        appendLine("}");
        appendLine("");
    }

    /**
     * Process a node dynamically based on its type
     */
    private void processNode(FlowNode node, FlowGraph flowGraph) {
        if (node == null)
            return;

        String elementType = node.getElementType();

        // Handle flows and sub-flows
        if (node.isFlow() || node.isSubFlow()) {
            processFlowOrSubFlow(node, flowGraph);
            return;
        }

        // Handle specific component types
        if ("flow-ref".equals(elementType)) {
            processFlowRef(node, flowGraph);
        } else if (node.isChoice() || "when".equals(elementType) || "otherwise".equals(elementType)) {
            processChoice(node, flowGraph);
        } else if (node.isErrorHandler()) {
            processErrorHandler(node, flowGraph);
        } else if (node.isScope()) {
            processScope(node, flowGraph);
        } else if ("listener".equals(elementType) || "request".equals(elementType)) {
            processHTTPComponent(node);
        } else if ("transform".equals(elementType)) {
            processTransform(node, flowGraph);
        } else {
            processGenericComponent(node, flowGraph);
        }
    }

    /**
     * Process transform component (ee:transform)
     * Aggregates payload and variable setting into a single step
     */
    private void processTransform(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing transform component");

        String label = node.getDisplayName();
        appendLine(":" + escapeString(label) + " <<Transform>>;");

        StringBuilder noteContent = new StringBuilder();

        for (FlowNode child : node.getChildren()) {
            if ("message".equals(child.getElementType())) {
                for (FlowNode grandChild : child.getChildren()) {
                    if ("set-payload".equals(grandChild.getElementType())) {
                        noteContent.append("Set Payload\\n");
                    }
                }
            } else if ("variables".equals(child.getElementType())) {
                for (FlowNode grandChild : child.getChildren()) {
                    if ("set-variable".equals(grandChild.getElementType())) {
                        String varName = grandChild.getAttribute("variableName");
                        noteContent.append("Set Variable: ").append(varName != null ? varName : "").append("\\n");
                    }
                }
            }
        }

        if (noteContent.length() > 0) {
            appendLine("note right");
            appendLine(noteContent.toString().trim());
            appendLine("end note");
        }
    }

    /**
     * Process flow or sub-flow with partition
     */
    private void processFlowOrSubFlow(FlowNode node, FlowGraph flowGraph) {
        String flowName = node.getAttribute("name");

        if (processedFlows.contains(flowName)) {
            appendLine("note right: Flow '" + escapeString(flowName) + "' (circular reference)");
            return;
        }

        processedFlows.add(flowName);
        logger.debug("Processing {}: {}", node.isFlow() ? "flow" : "sub-flow", flowName);

        String partitionLabel = node.isFlow() ? flowName : flowName + " (Sub-flow)";
        appendLine("partition \"" + escapeString(partitionLabel) + "\" {");
        indentLevel++;

        node.getChildren().forEach(child -> processNode(child, flowGraph));

        indentLevel--;
        appendLine("}");
        appendLine("");
    }

    /**
     * Process flow-ref
     */
    private void processFlowRef(FlowNode node, FlowGraph flowGraph) {
        String targetFlowName = node.getAttribute("name");
        logger.debug("Processing flow-ref: {}", targetFlowName);

        appendLine(":" + escapeString(node.getDisplayName()) + ";");

        flowGraph.getFlowOrSubFlow(targetFlowName).ifPresentOrElse(
                targetFlow -> {
                    if (!processedFlows.contains(targetFlowName)) {
                        appendLine("");
                        processNode(targetFlow, flowGraph);
                    }
                },
                () -> appendLine("note right: Referenced flow '" + targetFlowName + "' not found"));
    }

    /**
     * Process choice router dynamically
     */
    private void processChoice(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing choice router");

        appendLine(":" + escapeString(node.getDisplayName()) + " <<Router>>;");

        List<FlowNode> whenNodes = node.getChildren().stream()
                .filter(child -> "when".equals(child.getElementType()))
                .collect(Collectors.toList());

        Optional<FlowNode> otherwiseNode = node.getChildren().stream()
                .filter(child -> "otherwise".equals(child.getElementType()))
                .findFirst();

        boolean firstBranch = true;
        for (FlowNode whenNode : whenNodes) {
            String condition = whenNode.getAttribute("expression");
            String label = condition != null ? truncateExpression(condition) : "condition";

            if (firstBranch) {
                appendLine("if (" + escapeString(label) + "?) then (yes)");
                firstBranch = false;
            } else {
                appendLine("elseif (" + escapeString(label) + "?) then (yes)");
            }

            indentLevel++;
            whenNode.getChildren().forEach(child -> processNode(child, flowGraph));
            indentLevel--;
        }

        otherwiseNode.ifPresentOrElse(
                otherwise -> {
                    appendLine("else (no)");
                    indentLevel++;
                    otherwise.getChildren().forEach(child -> processNode(child, flowGraph));
                    indentLevel--;
                },
                () -> {
                    appendLine("else (no)");
                    indentLevel++;
                    appendLine(":No action;");
                    indentLevel--;
                });

        appendLine("endif");
        appendLine("");
    }

    /**
     * Process error handlers
     */
    private void processErrorHandler(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing error handler");

        appendLine("partition \"" + escapeString(node.getDisplayName()) + "\" {");
        indentLevel++;

        node.getChildren().forEach(errorChild -> {
            String errorType = errorChild.getAttribute("type");
            String label = errorChild.getDisplayName();
            if (errorType != null) {
                label += "\\n[" + errorType + "]";
            }

            appendLine("partition \"" + escapeString(label) + "\" {");
            indentLevel++;
            errorChild.getChildren().forEach(handler -> processNode(handler, flowGraph));
            indentLevel--;
            appendLine("}");
        });

        indentLevel--;
        appendLine("}");
    }

    /**
     * Process scope components (async, for-each, try, etc.)
     */
    private void processScope(FlowNode node, FlowGraph flowGraph) {
        logger.debug("Processing scope: {}", node.getElementType());

        String elementType = node.getElementType();

        if ("for-each".equals(elementType) || "parallel-foreach".equals(elementType)) {
            appendLine(":" + escapeString(node.getDisplayName()) + " <<Scope>>;");
            appendLine("repeat");
            indentLevel++;
            node.getChildren().forEach(child -> processNode(child, flowGraph));
            indentLevel--;
            appendLine("repeat while (more items?)");
        } else if ("scatter-gather".equals(elementType)) {
            appendLine(":" + escapeString(node.getDisplayName()) + " <<Scope>>;");
            appendLine("fork");
            indentLevel++;
            boolean firstRoute = true;
            for (FlowNode child : node.getChildren()) {
                if (!firstRoute)
                    appendLine("fork again");
                processNode(child, flowGraph);
                firstRoute = false;
            }
            indentLevel--;
            appendLine("end fork");
        } else {
            // Generic scope (async, try, etc.)
            appendLine("partition \"" + escapeString(node.getDisplayName()) + "\" {");
            indentLevel++;
            node.getChildren().forEach(child -> processNode(child, flowGraph));
            indentLevel--;
            appendLine("}");
        }
    }

    /**
     * Process HTTP components
     */
    private void processHTTPComponent(FlowNode node) {
        logger.debug("Processing HTTP component: {}", node.getElementType());

        String path = node.getAttribute("path");
        String method = node.getAttribute("method");
        String label = node.getDisplayName();

        if (path != null || method != null) {
            label += "\\n" + (method != null ? method + " " : "") + (path != null ? path : "");
        }

        appendLine(":" + escapeString(label) + " <<HTTP>>;");
    }

    /**
     * Process generic component using XSD metadata
     */
    private void processGenericComponent(FlowNode node, FlowGraph flowGraph) {
        String elementType = node.getElementType();
        logger.debug("Processing generic component: {}", elementType);

        // Determine stereotype based on element type
        String stereotype = determineStereotype(node);
        String label = node.getDisplayName();

        // Add additional context if available
        String expression = node.getAttribute("expression");
        String value = node.getAttribute("value");
        String message = node.getAttribute("message");

        if (expression != null) {
            label += "\\n" + truncateExpression(expression);
        } else if (value != null) {
            label += "\\n" + truncateExpression(value);
        } else if (message != null) {
            label += "\\n" + truncateExpression(message);
        }

        if (stereotype != null) {
            appendLine(":" + escapeString(label) + " <<" + stereotype + ">>;");
        } else {
            appendLine(":" + escapeString(label) + ";");
        }

        // Process children
        node.getChildren().forEach(child -> processNode(child, flowGraph));
    }

    /**
     * Determine stereotype for component based on type
     */
    private String determineStereotype(FlowNode node) {
        String elementType = node.getElementType();
        String namespace = node.getNamespace();

        if (ROUTER_TYPES.contains(elementType))
            return "Router";
        if (SCOPE_TYPES.contains(elementType))
            return "Scope";
        if (TRANSFORM_TYPES.contains(elementType))
            return "Transform";
        if (ERROR_TYPES.contains(elementType))
            return "Error";

        if (namespace != null) {
            if (namespace.contains("/http"))
                return "HTTP";
            if (namespace.contains("/db"))
                return "Database";
            if (namespace.contains("/file"))
                return "File";
            if (namespace.contains("/ee/"))
                return "Transform";
            if (namespace.contains("/apikit"))
                return "Router";
            if (namespace.contains("/jms"))
                return "JMS";
            if (namespace.contains("/vm"))
                return "VM";
        }

        return null;
    }

    /**
     * Append line with indentation
     */
    private void appendLine(String line) {
        plantUML.append(INDENT.repeat(indentLevel)).append(line).append("\n");
    }

    /**
     * Escape special characters for PlantUML
     */
    private String escapeString(String str) {
        if (str == null)
            return "";
        return str.replace("\"", "'")
                .replace("\n", "\\n")
                .replace("\r", "");
    }

    /**
     * Truncate long expressions
     */
    private String truncateExpression(String expression) {
        if (expression == null)
            return "";
        int maxLength = 50;
        if (expression.length() > maxLength) {
            return expression.substring(0, maxLength) + "...";
        }
        return expression;
    }

    /**
     * Write PlantUML to file
     */
    public void writeToFile(String outputPath, String content) throws IOException {
        logger.info("Writing PlantUML to file: {}", outputPath);
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(outputPath))) {
            writer.write(content);
        }
        logger.info("PlantUML file written successfully");
    }
}
