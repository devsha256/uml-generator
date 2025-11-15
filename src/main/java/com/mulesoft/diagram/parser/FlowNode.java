package com.mulesoft.diagram.parser;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a single node in the MuleSoft flow graph.
 * Can be a flow, sub-flow, component, choice, or error handler.
 */
public class FlowNode {
    
    public enum NodeType {
        FLOW,
        SUB_FLOW,
        FLOW_REF,
        CHOICE,
        WHEN,
        OTHERWISE,
        SET_PAYLOAD,
        LOGGER,
        TRANSFORM,
        HTTP_REQUEST,
        HTTP_LISTENER,
        SCHEDULER,
        ERROR_HANDLER,
        ON_ERROR_CONTINUE,
        ON_ERROR_PROPAGATE,
        FOR_EACH,
        SCATTER_GATHER,
        ASYNC,
        TRY,
        UNKNOWN
    }
    
    private String id;
    private String name;
    private NodeType type;
    private String expression;
    private String docName;
    private List<FlowNode> children;
    private FlowNode parent;
    private String targetFlowRef;
    
    public FlowNode(String id, NodeType type) {
        this.id = id;
        this.type = type;
        this.children = new ArrayList<>();
    }
    
    public FlowNode(String id, String name, NodeType type) {
        this(id, type);
        this.name = name;
    }
    
    // Getters and Setters
    public String getId() {
        return id;
    }
    
    public void setId(String id) {
        this.id = id;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public NodeType getType() {
        return type;
    }
    
    public void setType(NodeType type) {
        this.type = type;
    }
    
    public String getExpression() {
        return expression;
    }
    
    public void setExpression(String expression) {
        this.expression = expression;
    }
    
    public String getDocName() {
        return docName;
    }
    
    public void setDocName(String docName) {
        this.docName = docName;
    }
    
    public List<FlowNode> getChildren() {
        return children;
    }
    
    public void addChild(FlowNode child) {
        this.children.add(child);
        child.setParent(this);
    }
    
    public FlowNode getParent() {
        return parent;
    }
    
    public void setParent(FlowNode parent) {
        this.parent = parent;
    }
    
    public String getTargetFlowRef() {
        return targetFlowRef;
    }
    
    public void setTargetFlowRef(String targetFlowRef) {
        this.targetFlowRef = targetFlowRef;
    }
    
    public boolean hasChildren() {
        return !children.isEmpty();
    }
    
    @Override
    public String toString() {
        return "FlowNode{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", type=" + type +
                ", expression='" + expression + '\'' +
                ", children=" + children.size() +
                '}';
    }
}
