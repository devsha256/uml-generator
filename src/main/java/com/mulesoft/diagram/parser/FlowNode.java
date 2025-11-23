package com.mulesoft.diagram.parser;

import java.util.*;

/**
 * Immutable representation of a node in the MuleSoft flow graph.
 * Represents flows, sub-flows, components, routers, and scopes.
 */
public class FlowNode {
    
    private final String id;
    private final String name;
    private final String namespace;
    private final String elementType;
    private final Map<String, String> attributes;
    private final Map<String, String> metadata;
    private final String documentation;
    private final List<FlowNode> children;
    private FlowNode parent;
    
    private FlowNode(Builder builder) {
        this.id = builder.id;
        this.name = builder.name;
        this.namespace = builder.namespace;
        this.elementType = builder.elementType;
        this.attributes = Collections.unmodifiableMap(new HashMap<>(builder.attributes));
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
        this.documentation = builder.documentation;
        this.children = new ArrayList<>(builder.children);
    }
    
    // Getters
    public String getId() { return id; }
    public String getName() { return name; }
    public String getNamespace() { return namespace; }
    public String getElementType() { return elementType; }
    public Map<String, String> getAttributes() { return attributes; }
    public Map<String, String> getMetadata() { return metadata; }
    public String getDocumentation() { return documentation; }
    public List<FlowNode> getChildren() { return Collections.unmodifiableList(children); }
    public FlowNode getParent() { return parent; }
    
    public String getAttribute(String key) {
        return attributes.get(key);
    }
    
    public String getMetadataValue(String key) {
        return metadata.get(key);
    }
    
    public void setParent(FlowNode parent) {
        this.parent = parent;
    }
    
    public void addChild(FlowNode child) {
        this.children.add(child);
        child.setParent(this);
    }
    
    public boolean hasChildren() {
        return !children.isEmpty();
    }
    
    public boolean isFlow() {
        return "flow".equals(elementType);
    }
    
    public boolean isSubFlow() {
        return "sub-flow".equals(elementType);
    }
    
    public boolean isChoice() {
        return "choice".equals(elementType);
    }
    
    public boolean isErrorHandler() {
        return "error-handler".equals(elementType) || 
               "on-error-continue".equals(elementType) || 
               "on-error-propagate".equals(elementType);
    }
    
    public boolean isScope() {
        return "async".equals(elementType) || 
               "for-each".equals(elementType) || 
               "try".equals(elementType) ||
               "scatter-gather".equals(elementType);
    }
    
    public String getDisplayName() {
        // Try doc:name first, then name attribute, then element type
        String docName = attributes.get("doc:name");
        if (docName != null && !docName.isEmpty()) {
            return docName;
        }
        if (name != null && !name.isEmpty()) {
            return name;
        }
        return formatElementType(elementType);
    }
    
    private String formatElementType(String type) {
        if (type == null) return "Unknown";
        return Arrays.stream(type.split("-"))
                .map(word -> word.substring(0, 1).toUpperCase() + word.substring(1))
                .reduce((a, b) -> a + " " + b)
                .orElse(type);
    }
    
    @Override
    public String toString() {
        return String.format("FlowNode{id='%s', type='%s', name='%s', children=%d}", 
                id, elementType, getDisplayName(), children.size());
    }
    
    // Builder pattern for flexible construction
    public static class Builder {
        private String id;
        private String name;
        private String namespace;
        private String elementType;
        private Map<String, String> attributes = new HashMap<>();
        private Map<String, String> metadata = new HashMap<>();
        private String documentation;
        private List<FlowNode> children = new ArrayList<>();
        
        public Builder(String id, String namespace, String elementType) {
            this.id = id;
            this.namespace = namespace;
            this.elementType = elementType;
        }
        
        public Builder name(String name) {
            this.name = name;
            return this;
        }
        
        public Builder attribute(String key, String value) {
            if (value != null) {
                this.attributes.put(key, value);
            }
            return this;
        }
        
        public Builder attributes(Map<String, String> attributes) {
            this.attributes.putAll(attributes);
            return this;
        }
        
        public Builder metadata(String key, String value) {
            if (value != null) {
                this.metadata.put(key, value);
            }
            return this;
        }
        
        public Builder documentation(String documentation) {
            this.documentation = documentation;
            return this;
        }
        
        public Builder children(List<FlowNode> children) {
            this.children.addAll(children);
            return this;
        }
        
        public FlowNode build() {
            return new FlowNode(this);
        }
    }
}
