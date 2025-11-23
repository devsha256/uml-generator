package com.mulesoft.diagram.parser;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Represents the complete graph of flows and sub-flows in a MuleSoft application.
 * Maintains references to all flows and enables traversal from entry points.
 */
public class FlowGraph {
    
    private final Map<String, FlowNode> flows;
    private final Map<String, FlowNode> subFlows;
    private final Map<String, FlowNode> configurations;
    private FlowNode entryPoint;
    
    public FlowGraph() {
        this.flows = new HashMap<>();
        this.subFlows = new HashMap<>();
        this.configurations = new HashMap<>();
    }
    
    public void addFlow(String name, FlowNode flow) {
        flows.put(name, flow);
    }
    
    public void addSubFlow(String name, FlowNode subFlow) {
        subFlows.put(name, subFlow);
    }
    
    public void addConfiguration(String name, FlowNode config) {
        configurations.put(name, config);
    }
    
    public Optional<FlowNode> getFlow(String name) {
        return Optional.ofNullable(flows.get(name));
    }
    
    public Optional<FlowNode> getSubFlow(String name) {
        return Optional.ofNullable(subFlows.get(name));
    }
    
    public Optional<FlowNode> getFlowOrSubFlow(String name) {
        return Optional.ofNullable(flows.get(name))
                .or(() -> Optional.ofNullable(subFlows.get(name)));
    }
    
    public Optional<FlowNode> getConfiguration(String name) {
        return Optional.ofNullable(configurations.get(name));
    }
    
    public void setEntryPoint(FlowNode entryPoint) {
        this.entryPoint = entryPoint;
    }
    
    public void setEntryPointByName(String flowName) {
        this.entryPoint = flows.get(flowName);
        if (this.entryPoint == null) {
            this.entryPoint = subFlows.get(flowName);
        }
    }
    
    public Optional<FlowNode> getEntryPoint() {
        return Optional.ofNullable(entryPoint);
    }
    
    public Map<String, FlowNode> getFlows() {
        return Collections.unmodifiableMap(flows);
    }
    
    public Map<String, FlowNode> getSubFlows() {
        return Collections.unmodifiableMap(subFlows);
    }
    
    public Map<String, FlowNode> getConfigurations() {
        return Collections.unmodifiableMap(configurations);
    }
    
    public int getTotalNodes() {
        return flows.size() + subFlows.size();
    }
    
    public List<String> getAllFlowNames() {
        return flows.keySet().stream()
                .sorted()
                .collect(Collectors.toList());
    }
    
    public List<String> getAllSubFlowNames() {
        return subFlows.keySet().stream()
                .sorted()
                .collect(Collectors.toList());
    }
    
    /**
     * Find all flow-ref references in the graph
     */
    public Map<String, List<String>> getFlowReferences() {
        Map<String, List<String>> references = new HashMap<>();
        
        flows.forEach((name, flow) -> {
            List<String> refs = findFlowRefsRecursive(flow);
            if (!refs.isEmpty()) {
                references.put(name, refs);
            }
        });
        
        return references;
    }
    
    private List<String> findFlowRefsRecursive(FlowNode node) {
        List<String> refs = new ArrayList<>();
        
        if ("flow-ref".equals(node.getElementType())) {
            String refName = node.getAttribute("name");
            if (refName != null) {
                refs.add(refName);
            }
        }
        
        node.getChildren().forEach(child -> 
            refs.addAll(findFlowRefsRecursive(child))
        );
        
        return refs;
    }
    
    @Override
    public String toString() {
        return String.format("FlowGraph{flows=%d, subFlows=%d, entryPoint=%s}", 
                flows.size(), subFlows.size(), 
                entryPoint != null ? entryPoint.getName() : "none");
    }
}
