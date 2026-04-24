package com.mirpri.qemumanager;

import javafx.application.Application;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.io.*;
import java.util.Properties;

public class Main extends Application {

  private TextField memoryField;
  private TextField cpuField;
  private TextField diskImageField;
  private TextField additionalArgsField;
  private TextField sshPortField;
  private CheckBox graphicsCheckBox;
  private Button startButton;
  private Button stopButton;
  private ComboBox<String> presetsComboBox;
  private StringProperty qemuExecutable = new SimpleStringProperty("qemu-system-x86_64"); // Path to qemu binary

  public static void main(String[] args) {
    launch(args);
  }

  @Override
  public void start(Stage primaryStage) {
    primaryStage.setTitle("QEMU Manager");

    // Setup UI components
    memoryField = new TextField();
    memoryField.setPromptText("Memory (e.g., 4G)");

    cpuField = new TextField();
    cpuField.setPromptText("CPU Cores (e.g., 2)");

    diskImageField = new TextField();
    diskImageField.setPromptText("Disk Image (e.g., /path/to/image.qcow2)");

    additionalArgsField = new TextField();
    additionalArgsField.setPromptText("Additional Args");

    startButton = new Button("Start VM");
    stopButton = new Button("Stop VM");

    // Presets ComboBox
    presetsComboBox = new ComboBox<>();
    loadPresets();
    presetsComboBox.setOnAction(event -> loadPreset());

    // Layout
    GridPane root = new GridPane();
    root.setAlignment(Pos.CENTER);
    root.setHgap(10);
    root.setVgap(10);
    root.setPadding(new javafx.geometry.Insets(20));

    sshPortField = new TextField();
    sshPortField.setPromptText("Host Port (e.g., 2222)");

    graphicsCheckBox = new CheckBox("Enable GUI");
    graphicsCheckBox.setSelected(true);

    Button savePresetButton = new Button("Save Preset");
    savePresetButton.setOnAction(e -> {
      TextInputDialog dialog = new TextInputDialog("new_preset");
      dialog.setTitle("Save Preset");
      dialog.setHeaderText("Enter a name for the new preset:");
      dialog.setContentText("Name:");
      dialog.showAndWait().ifPresent(this::savePreset);
    });

    root.add(new Label("Memory:"), 0, 0);
    root.add(memoryField, 1, 0);
    root.add(new Label("CPU Cores:"), 0, 1);
    root.add(cpuField, 1, 1);
    root.add(new Label("Disk Image:"), 0, 2);
    root.add(diskImageField, 1, 2);
    root.add(new Label("SSH Port:"), 0, 3);
    root.add(sshPortField, 1, 3);
    root.add(new Label("Graphics:"), 0, 4);
    root.add(graphicsCheckBox, 1, 4);
    root.add(new Label("Additional Args:"), 0, 5);
    root.add(additionalArgsField, 1, 5);
    
    root.add(new Label("Saved Presets:"), 0, 6);
    HBox presetsBox = new HBox(10, presetsComboBox, savePresetButton);
    root.add(presetsBox, 1, 6);

    HBox buttonsBox = new HBox(10, startButton, stopButton);
    buttonsBox.setAlignment(Pos.CENTER);
    root.add(buttonsBox, 0, 7, 2, 1);

    startButton.setOnAction(event -> startQemu());
    stopButton.setOnAction(event -> stopQemu());

    // Scene setup
    Scene scene = new Scene(root, 450, 400);
    primaryStage.setScene(scene);
    primaryStage.show();
  }

  private void startQemu() {
    String memory = memoryField.getText();
    String cpu = cpuField.getText();
    String diskImage = diskImageField.getText();
    String sshPort = sshPortField.getText();
    boolean useGraphics = graphicsCheckBox.isSelected();
    String additionalArgs = additionalArgsField.getText();

    // Build the command
    StringBuilder commandBuilder = new StringBuilder(qemuExecutable.get());

    if (memory != null && !memory.trim().isEmpty()) {
      commandBuilder.append(" -m ").append(memory.trim());
    }
    if (cpu != null && !cpu.trim().isEmpty()) {
      commandBuilder.append(" -smp ").append(cpu.trim());
    }
    if (diskImage != null && !diskImage.trim().isEmpty()) {
      commandBuilder.append(" -hda ").append(diskImage.trim());
    }
    if (sshPort != null && !sshPort.trim().isEmpty()) {
      commandBuilder.append(" -nic user,hostfwd=tcp::").append(sshPort.trim()).append("-:22");
    }
    if (!useGraphics) {
      commandBuilder.append(" -nographic");
    }
    if (additionalArgs != null && !additionalArgs.trim().isEmpty()) {
      commandBuilder.append(" ").append(additionalArgs.trim());
    }

    String command = commandBuilder.toString();
    System.out.println("Starting QEMU with command: " + command);

    // Run the QEMU command
    try {
      ProcessBuilder processBuilder = new ProcessBuilder(command.split(" "));
      processBuilder.start();
    } catch (IOException e) {
      e.printStackTrace();
    }
  }

  private void stopQemu() {
    // Implement stopping QEMU logic, for simplicity, we'll just print a message
    System.out.println("Stopping QEMU (not implemented in this example).");

    // Here, you would need to send a shutdown signal to QEMU.
  }

  private void loadPresets() {
    // Load saved presets from a properties file
    File presetsFile = new File("qemu_presets.properties");
    if (presetsFile.exists()) {
      try (FileInputStream input = new FileInputStream(presetsFile)) {
        Properties properties = new Properties();
        properties.load(input);
        java.util.Set<String> presetNames = new java.util.HashSet<>();
        for (String key : properties.stringPropertyNames()) {
          int dotIndex = key.indexOf('.');
          if (dotIndex != -1) {
            presetNames.add(key.substring(0, dotIndex));
          }
        }
        presetsComboBox.getItems().addAll(presetNames);
      } catch (IOException e) {
        e.printStackTrace();
      }
    }
  }

  private void loadPreset() {
    // Load the preset into the fields
    String selectedPreset = presetsComboBox.getValue();
    if (selectedPreset != null) {
      try (FileInputStream input = new FileInputStream("qemu_presets.properties")) {
        Properties properties = new Properties();
        properties.load(input);
        memoryField.setText(properties.getProperty(selectedPreset + ".memory", ""));
        cpuField.setText(properties.getProperty(selectedPreset + ".cpu", ""));
        diskImageField.setText(properties.getProperty(selectedPreset + ".disk", ""));
        sshPortField.setText(properties.getProperty(selectedPreset + ".ssh", ""));
        graphicsCheckBox.setSelected(Boolean.parseBoolean(properties.getProperty(selectedPreset + ".graphics", "true")));
        additionalArgsField.setText(properties.getProperty(selectedPreset + ".args", ""));
      } catch (IOException e) {
        e.printStackTrace();
      }
    }
  }

  private void savePreset(String name) {
    Properties properties = new Properties();
    File presetsFile = new File("qemu_presets.properties");
    if (presetsFile.exists()) {
      try (FileInputStream input = new FileInputStream(presetsFile)) {
        properties.load(input);
      } catch (IOException e) {
        e.printStackTrace();
      }
    }

    properties.setProperty(name + ".memory", memoryField.getText());
    properties.setProperty(name + ".cpu", cpuField.getText());
    properties.setProperty(name + ".disk", diskImageField.getText());
    properties.setProperty(name + ".ssh", sshPortField.getText());
    properties.setProperty(name + ".graphics", String.valueOf(graphicsCheckBox.isSelected()));
    properties.setProperty(name + ".args", additionalArgsField.getText());

    try (FileOutputStream output = new FileOutputStream("qemu_presets.properties")) {
      properties.store(output, null);
      if (!presetsComboBox.getItems().contains(name)) {
        presetsComboBox.getItems().add(name);
      }
      presetsComboBox.setValue(name);
    } catch (IOException e) {
      e.printStackTrace();
    }
  }
}