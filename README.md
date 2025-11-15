# README.md - MuleSoft to PlantUML Flowchart Generator

```markdown
# 🎨 MuleSoft to PlantUML Flowchart Generator

![Java](https://img.shields.io/badge/Java-11+-orange.svg)
![Maven](https://img.shields.io/badge/Maven-3.6+-blue.svg)
![MuleSoft](https://img.shields.io/badge/MuleSoft-4.3+-00A3E0.svg)
![PlantUML](https://img.shields.io/badge/PlantUML-1.2025.4-green.svg)
![License](https://img.shields.io/badge/License-MIT-yellow.svg)

Automatically generate PlantUML activity diagrams from MuleSoft REST API XML configurations. This tool parses MuleSoft flows, sub-flows, choices, error handlers, and various components to create visual documentation of your API flows.

## 📋 Table of Contents

- [Features](#features)
- [Architecture](#architecture)
- [Prerequisites](#prerequisites)
- [Installation](#installation)
- [Quick Start](#quick-start)
- [Usage](#usage)
- [Example MuleSoft Project](#example-mulesoft-project)
- [Generated Diagram Examples](#generated-diagram-examples)
- [CI/CD Integration](#cicd-integration)
- [Project Structure](#project-structure)
- [Configuration](#configuration)
- [Supported MuleSoft Components](#supported-mulesoft-components)
- [Troubleshooting](#troubleshooting)
- [Contributing](#contributing)
- [License](#license)

## ✨ Features

- 🔍 **Automatic Flow Discovery** - Parses all XML files in `src/main/mule` directory
- 🎯 **Entry Point Tracing** - Follows flow references from specified entry point
- 🌲 **Complete Flow Graph** - Builds internal representation of flows, sub-flows, and components
- 📊 **PlantUML Generation** - Converts flow graph to PlantUML activity diagram syntax
- 🎨 **Styled Diagrams** - Color-coded components (HTTP, Transform, Error Handlers, Choices)
- 🖼️ **PNG Rendering** - Optional automatic rendering to PNG images
- 🔄 **Choice Router Support** - Visualizes conditional branching with when/otherwise
- ⚠️ **Error Handler Visualization** - Shows error handling paths
- 🔁 **Loop Support** - Represents for-each and scatter-gather patterns
- 📝 **Comprehensive Logging** - Detailed progress and error information
- ⚡ **CLI Interface** - Easy command-line usage with picocli
- 🔧 **Extensible Architecture** - Support for custom component handlers


## 📦 Prerequisites

- **Java 11+** - For running the application
- **Maven 3.6+** - For building the project
- **MuleSoft 4.3+** - For the source XML configurations
- **PlantUML** (optional) - For manual diagram rendering

## 🚀 Installation

### Build

```
# Build the project
mvn clean package

# The executable JAR will be created at:
# target/mule2plantuml-1.0.0-jar-with-dependencies.jar
```

### Create Executable Script (Optional)

**Linux/macOS:**
```
cat > mule2uml << 'EOF'
#!/bin/bash
java -jar "$(dirname "$0")/target/mule2plantuml-1.0.0-jar-with-dependencies.jar" "$@"
EOF
chmod +x mule2uml
```

**Windows (mule2uml.bat):**
```
@echo off
java -jar "%~dp0target\mule2plantuml-1.0.0-jar-with-dependencies.jar" %*
```

## 🎬 Quick Start

### Basic Usage

```
java -jar target/mule2plantuml-1.0.0-jar-with-dependencies.jar \
  --src ./my-mule-project/src \
  --entry api-main \
  --out ./api_flow.puml
```

### With PNG Rendering

```
java -jar target/mule2plantuml-1.0.0-jar-with-dependencies.jar \
  --src ./my-mule-project/src \
  --entry api-main \
  --out ./api_flow.puml \
  --render
```

### Using the Script

```
./mule2uml --src ./src --entry api-main --out output.puml --render
```

## 📖 Usage

### Command-Line Options

```
Usage: mule2uml [-hv] [--render] [-e=<entryFlow>] [-o=<outputPath>]
                [-s=<srcPath>]

Generate PlantUML activity diagrams from MuleSoft XML configurations

Options:
  -s, --src=<srcPath>      Path to the MuleSoft src directory
                             Default: ./src
  -e, --entry=<entryFlow>  Entry point flow name (required)
                             Example: api-main
  -o, --out=<outputPath>   Output file path for PlantUML diagram
                             Default: ./output.puml
  -r, --render             Render PlantUML to PNG image
  -v, --verbose            Enable verbose logging
  -h, --help               Show this help message and exit
      --version            Print version information and exit
```

### Examples

**Generate diagram for specific entry point:**
```
java -jar mule2plantuml.jar -s ./src -e api-main -o api.puml
```

**Generate multiple diagrams:**
```
# Main API flow
./mule2uml -s ./src -e api-main -o diagrams/api-main.puml -r

# Order processing flow
./mule2uml -s ./src -e order-processing -o diagrams/order.puml -r

# User authentication flow
./mule2uml -s ./src -e user-auth -o diagrams/auth.puml -r
```

**Verbose output for debugging:**
```
./mule2uml -s ./src -e api-main -o output.puml --verbose
```

## 🎯 Example MuleSoft Project

This repository includes a sample MuleSoft configuration (`api-main.xml`) that demonstrates CRUD operations using the File Connector:

### Sample API Endpoints

- **POST** `/api/files?filename=test.txt` - Create a new file
- **GET** `/api/files?filename=test.txt` - Read a specific file
- **GET** `/api/list` - List all files
- **PUT** `/api/files?filename=test.txt` - Update file content
- **DELETE** `/api/files?filename=test.txt` - Delete a file

### Running the Sample

```
# Generate diagram from sample API
./mule2uml --src ./sample-mule-project/src --entry api-main --out sample.puml --render
```

## 📊 Generated Diagram Examples

### Example Output

```
@startuml

skinparam activity {
  BackgroundColor<<Choice>> LightYellow
  BackgroundColor<<Error>> LightCoral
  BackgroundColor<<Transform>> LightBlue
  BackgroundColor<<HTTP>> LightGreen
}

start

partition "api-main" {
  :HTTP Listener - API Entry Point <<HTTP>>;
  :Log Incoming Request;
  :Route by HTTP Method <<Choice>>;
  
  if (httpMethod == 'POST'?) then (yes)
    :Log CREATE Operation;
    :Call create-file-flow;
  elseif (httpMethod == 'GET'?) then (yes)
    :Log READ Operation;
    if (requestPath contains '/list'?) then (yes)
      :Call list-files-flow;
    else (no)
      :Call read-file-flow;
    endif
  elseif (httpMethod == 'PUT'?) then (yes)
    :Log UPDATE Operation;
    :Call update-file-flow;
  elseif (httpMethod == 'DELETE'?) then (yes)
    :Log DELETE Operation;
    :Call delete-file-flow;
  else (no)
    :Log Invalid Method;
    :Set Error Response;
  endif
  
  :Log Response;
}

partition "create-file-flow (Sub-flow)" {
  :Log Create Start;
  :Set Filename;
  :Write File;
  :Transform to Success Response <<Transform>>;
}

stop

@enduml
```

### Rendered Diagram

The tool generates color-coded activity diagrams showing:
- Flow entry points (green)
- Choice routers (yellow)
- Transform operations (blue)
- Error handlers (red)
- Standard operations (white)

## ⚙️ Configuration

### Maven Dependencies

Key dependencies used in this project:

```
<!-- XML Parsing -->
<dependency>
    <groupId>org.dom4j</groupId>
    <artifactId>dom4j</artifactId>
    <version>2.1.4</version>
</dependency>

<!-- PlantUML -->
<dependency>
    <groupId>net.sourceforge.plantuml</groupId>
    <artifactId>plantuml</artifactId>
    <version>1.2025.4</version>
</dependency>

<!-- CLI Framework -->
<dependency>
    <groupId>info.picocli</groupId>
    <artifactId>picocli</artifactId>
    <version>4.7.5</version>
</dependency>
```

### Logging Configuration

Edit `src/main/resources/logback.xml` to adjust logging levels:

```
<configuration>
    <appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
        <encoder>
            <pattern>%d{HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n</pattern>
        </encoder>
    </appender>
    
    <logger name="com.mulesoft.diagram" level="INFO"/>
    
    <root level="INFO">
        <appender-ref ref="STDOUT"/>
    </root>
</configuration>
```

## 🔧 Supported MuleSoft Components

### Flows and Scopes
- ✅ Flow
- ✅ Sub-flow
- ✅ Async
- ✅ Try
- ✅ For-each
- ✅ Scatter-gather

### Routers
- ✅ Choice (when/otherwise)
- ✅ Flow-ref

### Core Components
- ✅ Logger
- ✅ Set-payload
- ✅ Set-variable
- ✅ Transform Message (DataWeave)

### Connectors
- ✅ HTTP Listener
- ✅ HTTP Request
- ✅ File Connector (read, write, list, delete)
- ⚠️ Database Connector (basic support)
- ⚠️ JMS Connector (basic support)

### Error Handling
- ✅ Error-handler
- ✅ On-error-continue
- ✅ On-error-propagate

### Custom Components
- ⚠️ Generic component support (displayed with prefix:name)

## 🔍 Troubleshooting

### Common Issues

**Issue: Flow not found**
```
Entry flow 'api-main' not found. Available flows:
  - order-processing
  - user-auth
```
**Solution:** Verify the flow name matches exactly (case-sensitive). Use `--verbose` to see all discovered flows.

**Issue: PlantUML rendering fails**
```
Error rendering PNG diagram
```
**Solution:** 
- Ensure PlantUML dependency is correctly installed
- Check system has sufficient memory for large diagrams
- Try generating `.puml` file first, then render manually

**Issue: XML parsing errors**
```
Error parsing XML file: api-main.xml
```
**Solution:**
- Validate XML syntax
- Ensure all namespaces are properly declared
- Check for malformed elements

**Issue: Build fails with plugin error**
```
Plugin com.github.plantuml-maven:plantuml-maven-plugin:1.5.4 not found
```
**Solution:** Update POM to use correct PlantUML plugin:
```
<plugin>
    <groupId>com.github.davidmoten</groupId>
    <artifactId>plantuml-maven-plugin</artifactId>
    <version>0.2.14</version>
</plugin>
```

### Debug Mode

Enable verbose logging for detailed troubleshooting:

```
java -jar mule2plantuml.jar -s ./src -e api-main -o output.puml --verbose
```

### Development Setup

```
# Clone your fork
git clone https://github.com/your-username/mule2plantuml.git
cd mule2plantuml

# Build and test
mvn clean install

# Run tests
mvn test

# Create a test flow
./mule2uml -s ./test-project/src -e test-flow -o test.puml -v
```

### Adding Custom Component Support

To add support for a new MuleSoft component:

1. Add node type to `FlowNode.NodeType` enum
2. Implement parser method in `MuleXMLParser.java`
3. Implement generator method in `PlantUMLGenerator.java`
4. Add test case

Example:
```
// FlowNode.java
public enum NodeType {
    // ... existing types
    CUSTOM_COMPONENT
}

// MuleXMLParser.java
private FlowNode parseCustomComponent(Element element) {
    // Parsing logic
}

// PlantUMLGenerator.java
private void processCustomComponent(FlowNode node) {
    // Generation logic
}
```

## 🚀 Roadmap

- [ ] Support for RAML/OAS integration
- [ ] Interactive HTML diagrams
- [ ] VSCode extension
- [ ] Real-time diagram updates
- [ ] Subflow drill-down views
- [ ] Export to multiple formats (SVG, PDF)
- [ ] Batch processing multiple entry points
- [ ] Custom styling templates
- [ ] Diagram comparison (diff visualization)

---
