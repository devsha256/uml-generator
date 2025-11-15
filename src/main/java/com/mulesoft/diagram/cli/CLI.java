package com.mulesoft.diagram.cli;

import com.mulesoft.diagram.generator.PlantUMLGenerator;
import com.mulesoft.diagram.parser.FlowGraph;
import com.mulesoft.diagram.parser.MuleXMLParser;
import net.sourceforge.plantuml.SourceStringReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.concurrent.Callable;

/**
 * Command-line interface for MuleSoft to PlantUML generator.
 */
@Command(
    name = "mule2uml",
    mixinStandardHelpOptions = true,
    version = "1.0.0",
    description = "Generate PlantUML activity diagrams from MuleSoft XML configurations"
)
public class CLI implements Callable<Integer> {
    
    private static final Logger logger = LoggerFactory.getLogger(CLI.class);
    
    @Option(
        names = {"-s", "--src"},
        description = "Path to the MuleSoft src directory (default: ./src)",
        defaultValue = "./src"
    )
    private String srcPath;
    
    @Option(
        names = {"-e", "--entry"},
        description = "Entry point flow name (the main REST API flow)",
        required = true
    )
    private String entryFlow;
    
    @Option(
        names = {"-o", "--out"},
        description = "Output file path for PlantUML diagram (default: ./output.puml)",
        defaultValue = "./output.puml"
    )
    private String outputPath;
    
    @Option(
        names = {"-r", "--render"},
        description = "Render PlantUML to PNG image"
    )
    private boolean render;
    
    @Option(
        names = {"-v", "--verbose"},
        description = "Enable verbose logging"
    )
    private boolean verbose;
    
    public static void main(String[] args) {
        int exitCode = new CommandLine(new CLI()).execute(args);
        System.exit(exitCode);
    }
    
    @Override
    public Integer call() throws Exception {
        try {
            logger.info("=== MuleSoft to PlantUML Generator ===");
            logger.info("Source directory: {}", srcPath);
            logger.info("Entry flow: {}", entryFlow);
            logger.info("Output file: {}", outputPath);
            
            // Parse MuleSoft XML configurations
            MuleXMLParser parser = new MuleXMLParser();
            FlowGraph flowGraph = parser.parseDirectory(srcPath);
            
            logger.info("Parsed {} flows and {} sub-flows", 
                    flowGraph.getFlows().size(), 
                    flowGraph.getSubFlows().size());
            
            // Set entry point
            parser.setEntryPoint(entryFlow);
            
            if (flowGraph.getEntryPoint() == null) {
                logger.error("Entry flow '{}' not found. Available flows:", entryFlow);
                flowGraph.getFlows().keySet().forEach(name -> logger.error("  - {}", name));
                return 1;
            }
            
            // Generate PlantUML
            PlantUMLGenerator generator = new PlantUMLGenerator();
            String plantUMLContent = generator.generate(flowGraph);
            
            // Write to file
            generator.writeToFile(outputPath, plantUMLContent);
            
            logger.info("PlantUML diagram generated successfully: {}", outputPath);
            
            // Optionally render to PNG
            if (render) {
                renderToPNG(plantUMLContent, outputPath);
            }
            
            return 0;
            
        } catch (IOException e) {
            logger.error("Error processing MuleSoft configurations", e);
            return 1;
        } catch (Exception e) {
            logger.error("Unexpected error", e);
            return 1;
        }
    }
    
    /**
     * Renders PlantUML content to PNG image.
     */
    private void renderToPNG(String plantUMLContent, String pumlPath) {
        try {
            String pngPath = pumlPath.replace(".puml", ".png");
            
            logger.info("Rendering diagram to PNG: {}", pngPath);
            
            SourceStringReader reader = new SourceStringReader(plantUMLContent);
            FileOutputStream pngFile = new FileOutputStream(new File(pngPath));
            reader.outputImage(pngFile);
            pngFile.close();
            
            logger.info("PNG diagram rendered successfully: {}", pngPath);
            
        } catch (IOException e) {
            logger.error("Error rendering PNG diagram", e);
        }
    }
}
