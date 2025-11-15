package com.mulesoft.diagram.parser;

import java.util.HashMap;
import java.util.Map;

/**
 * Represents the complete graph of flows and sub-flows in a MuleSoft application.
 * Maintains references to all flows and enables traversal from entry points.
 */
public class FlowGraph {
    
    private Map<String, FlowNode> flows;
    private Map<String, FlowNode> subFlows;
    private FlowNode entryPoint;
    
    public FlowGraph() {
        this.flows = new HashMap<>();
        this.subFlows = new HashMap<>();
    }
    
    public void addFlow(String name, FlowNode flow) {
        flows.put(name, flow);
    }
    
    public void addSubFlow(String name, FlowNode subFlow) {
        subFlows.put(name, subFlow);
    }
    
    public FlowNode getFlow(String name) {
        return flows.get(name);
    }
    
    public FlowNode getSubFlow(String name) {
        return subFlows.get(name);
    }
    
    public FlowNode getFlowOrSubFlow(String name) {
        FlowNode node = flows.get(name);
        if (node == null) {
            node = subFlows.get(name);
        }
        return node;
    }
    
    public void setEntryPoint(FlowNode entryPoint) {
        this.entryPoint = entryPoint;
    }
    
    public FlowNode getEntryPoint() {
        return entryPoint;
    }
    
    public Map<String, FlowNode> getFlows() {
        return flows;
    }
    
    public Map<String, FlowNode> getSubFlows() {
        return subFlows;
    }
    
    public int getTotalNodes() {
        return flows.size() + subFlows.size();
    }
}
