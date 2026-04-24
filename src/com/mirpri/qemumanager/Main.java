package com.mirpri.qemumanager;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.io.*;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

public class Main extends Application {

  // Global executable path removed in favor of per-preset
  private Map<String, Process> activeProcesses = new HashMap<>();
  private VBox cardsContainer;

  public static void main(String[] args) {
    launch(args);
  }

  @Override
  public void start(Stage primaryStage) {
    primaryStage.setTitle("QEMU Manager");

    try {
        InputStream iconStream = getClass().getResourceAsStream("/icon.png");
        if (iconStream != null) {
            primaryStage.getIcons().add(new Image(iconStream));
        }
    } catch (Exception e) {
        System.err.println("Could not load application icon: " + e.getMessage());
    }

    BorderPane root = new BorderPane();

    // Top: Title and Create button
    HBox topBar = new HBox(10);
    topBar.setPadding(new Insets(15));
    topBar.setAlignment(Pos.CENTER_LEFT);
    Label title = new Label("QEMU Presets");
    title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    Button createButton = new Button("Create New Preset");
    createButton.setStyle("-fx-font-weight: bold; -fx-base: #4caf50; -fx-text-fill: white;");
    createButton.setOnAction(e -> showEditDialog(null));

    topBar.getChildren().addAll(title, spacer, createButton);
    root.setTop(topBar);

    // Center: List of cards
    cardsContainer = new VBox(10);
    cardsContainer.setPadding(new Insets(15));
    cardsContainer.setStyle("-fx-background-color: #f4f4f4;");

    ScrollPane scrollPane = new ScrollPane(cardsContainer);
    scrollPane.setFitToWidth(true);
    scrollPane.setStyle("-fx-background-color: transparent;");
    root.setCenter(scrollPane);

    refreshCards();

    Scene scene = new Scene(root, 650, 500);
    primaryStage.setScene(scene);
    primaryStage.show();
  }

  private void refreshCards() {
    cardsContainer.getChildren().clear();
    Properties properties = loadAllProperties();
    Set<String> presetNames = new TreeSet<>();
    for (String key : properties.stringPropertyNames()) {
      int dotIndex = key.indexOf('.');
      if (dotIndex != -1) {
        presetNames.add(key.substring(0, dotIndex));
      }
    }

    if (presetNames.isEmpty()) {
      Label emptyLabel = new Label("No presets found. Click 'Create New Preset' to get started.");
      emptyLabel.setStyle("-fx-text-fill: #888; -fx-font-style: italic;");
      cardsContainer.getChildren().add(emptyLabel);
    } else {
      for (String name : presetNames) {
        cardsContainer.getChildren().add(createPresetCard(name, properties));
      }
    }
  }

  private Node createPresetCard(String name, Properties props) {
    HBox card = new HBox(15);
    card.setStyle(
        "-fx-background-color: white; -fx-border-color: #ddd; -fx-border-radius: 5; -fx-background-radius: 5; -fx-padding: 15; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.1), 5, 0, 0, 2);");
    card.setAlignment(Pos.CENTER_LEFT);

    VBox info = new VBox(8);
    Label nameLabel = new Label(name);
    nameLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

    String mem = props.getProperty(name + ".memory", "N/A");
    if (mem.isEmpty())
      mem = "N/A";
    String cpu = props.getProperty(name + ".cpu", "N/A");
    if (cpu.isEmpty())
      cpu = "N/A";
    String disk = props.getProperty(name + ".disk", "N/A");
    if (disk.isEmpty())
      disk = "N/A";

    String exec = props.getProperty(name + ".exec", "qemu-system-x86_64");
    Label detailsLabel = new Label(String.format("%s  |  RAM: %s  |  CPU: %s  |  Disk: %s", exec, mem, cpu, disk));
    detailsLabel.setStyle("-fx-text-fill: #666; -fx-font-size: 12px;");
    info.getChildren().addAll(nameLabel, detailsLabel);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    Button runBtn = new Button("Run");
    runBtn.setStyle("-fx-base: #2196f3; -fx-text-fill: white; -fx-font-weight: bold;");
    runBtn.setMinWidth(Region.USE_PREF_SIZE);

    Button editBtn = new Button("Edit");
    editBtn.setMinWidth(Region.USE_PREF_SIZE);

    Button stopBtn = new Button("Stop");
    stopBtn.setStyle("-fx-base: #f44336; -fx-text-fill: white;");
    stopBtn.setMinWidth(Region.USE_PREF_SIZE);

    Button deleteBtn = new Button("Delete");
    deleteBtn.setMinWidth(Region.USE_PREF_SIZE);

    Process p = activeProcesses.get(name);
    boolean isRunning = p != null && p.isAlive();

    runBtn.setDisable(isRunning);
    stopBtn.setDisable(!isRunning);
    editBtn.setDisable(isRunning); // Prevent edit while running
    deleteBtn.setDisable(isRunning);

    runBtn.setOnAction(e -> {
      startQemu(name, props);
      refreshCards();
    });

    stopBtn.setOnAction(e -> {
      stopQemu(name);
      refreshCards();
    });

    editBtn.setOnAction(e -> showEditDialog(name));

    deleteBtn.setOnAction(e -> {
      Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Are you sure you want to delete preset '" + name + "'?");
      confirm.showAndWait().ifPresent(response -> {
        if (response == ButtonType.OK) {
          deletePreset(name);
          refreshCards();
        }
      });
    });

    HBox buttons = new HBox(8, runBtn, stopBtn, editBtn, deleteBtn);
    buttons.setAlignment(Pos.CENTER);
    card.getChildren().addAll(info, spacer, buttons);

    return card;
  }

  private void showEditDialog(String presetName) {
    Dialog<ButtonType> dialog = new Dialog<>();
    dialog.setTitle(presetName == null ? "Create Preset" : "Edit Preset: " + presetName);
    dialog.setHeaderText(
        presetName == null ? "Enter details for the new QEMU preset." : "Modify details for " + presetName + ".");

    GridPane grid = new GridPane();
    grid.setHgap(10);
    grid.setVgap(10);
    grid.setPadding(new Insets(20));

    TextField nameField = new TextField();
    if (presetName != null) {
      nameField.setText(presetName);
    } else {
      nameField.setPromptText("e.g., debian_vm");
    }

    TextField execField = new TextField();
    execField.setText("qemu-system-x86_64");
    execField.setPromptText("e.g., qemu-system-x86_64");
    TextField memField = new TextField();
    memField.setPromptText("e.g., 4G");
    TextField cpuField = new TextField();
    cpuField.setPromptText("e.g., 2");
    TextField diskField = new TextField();
    diskField.setPromptText("e.g., /path/to/image.qcow2");
    TextField sshField = new TextField();
    sshField.setPromptText("e.g., 2222, empty for none");
    CheckBox graphicsBox = new CheckBox("Enable GUI");
    graphicsBox.setSelected(true);
    TextField argsField = new TextField();
    argsField.setPromptText("e.g., -cdrom os.iso");

    if (presetName != null) {
      Properties props = loadAllProperties();
      execField.setText(props.getProperty(presetName + ".exec", "qemu-system-x86_64"));
      memField.setText(props.getProperty(presetName + ".memory", ""));
      cpuField.setText(props.getProperty(presetName + ".cpu", ""));
      diskField.setText(props.getProperty(presetName + ".disk", ""));
      sshField.setText(props.getProperty(presetName + ".ssh", ""));
      graphicsBox.setSelected(Boolean.parseBoolean(props.getProperty(presetName + ".graphics", "true")));
      argsField.setText(props.getProperty(presetName + ".args", ""));
    }

    grid.add(new Label("Name:"), 0, 0);
    grid.add(nameField, 1, 0);
    grid.add(new Label("Executable:"), 0, 1);
    grid.add(execField, 1, 1);
    grid.add(new Label("Memory:"), 0, 2);
    grid.add(memField, 1, 2);
    grid.add(new Label("CPU Cores:"), 0, 3);
    grid.add(cpuField, 1, 3);
    grid.add(new Label("Disk Image:"), 0, 4);
    grid.add(diskField, 1, 4);
    grid.add(new Label("SSH Port:"), 0, 5);
    grid.add(sshField, 1, 5);
    grid.add(new Label("Graphics:"), 0, 6);
    grid.add(graphicsBox, 1, 6);
    grid.add(new Label("Additional Args:"), 0, 7);
    grid.add(argsField, 1, 7);

    dialog.getDialogPane().setContent(grid);
    dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

    // Disable OK button if name is empty
    Node okButton = dialog.getDialogPane().lookupButton(ButtonType.OK);
    okButton.setDisable(nameField.getText().trim().isEmpty() || nameField.getText().contains("."));
    nameField.textProperty().addListener((observable, oldValue, newValue) -> {
      okButton.setDisable(newValue.trim().isEmpty() || newValue.contains("."));
    });

    dialog.setResultConverter(dialogButton -> {
      if (dialogButton == ButtonType.OK) {
        String newName = nameField.getText().trim();
        if (!newName.isEmpty()) {
          if (presetName != null && !presetName.equals(newName)) {
            deletePreset(presetName);
          }
          savePresetValues(newName, execField.getText().trim(), memField.getText().trim(), cpuField.getText().trim(),
              diskField.getText().trim(),
              sshField.getText().trim(), graphicsBox.isSelected(), argsField.getText().trim());
        }
      }
      return null;
    });

    dialog.showAndWait();
    refreshCards();
  }

  private void savePresetValues(String name, String exec, String mem, String cpu, String disk, String ssh,
      boolean graphics, String args) {
    Properties properties = loadAllProperties();
    properties.setProperty(name + ".exec", exec);
    properties.setProperty(name + ".memory", mem);
    properties.setProperty(name + ".cpu", cpu);
    properties.setProperty(name + ".disk", disk);
    properties.setProperty(name + ".ssh", ssh);
    properties.setProperty(name + ".graphics", String.valueOf(graphics));
    properties.setProperty(name + ".args", args);
    saveAllProperties(properties);
  }

  private void deletePreset(String name) {
    Properties properties = loadAllProperties();
    properties.remove(name + ".exec");
    properties.remove(name + ".memory");
    properties.remove(name + ".cpu");
    properties.remove(name + ".disk");
    properties.remove(name + ".ssh");
    properties.remove(name + ".graphics");
    properties.remove(name + ".args");
    saveAllProperties(properties);
  }

  private Properties loadAllProperties() {
    Properties properties = new Properties();
    File presetsFile = new File("qemu_presets.properties");
    if (presetsFile.exists()) {
      try (FileInputStream input = new FileInputStream(presetsFile)) {
        properties.load(input);
      } catch (IOException e) {
        e.printStackTrace();
      }
    }
    return properties;
  }

  private void saveAllProperties(Properties properties) {
    try (FileOutputStream output = new FileOutputStream("qemu_presets.properties")) {
      properties.store(output, null);
    } catch (IOException e) {
      e.printStackTrace();
    }
  }

  private void startQemu(String name, Properties props) {
    String exec = props.getProperty(name + ".exec", "qemu-system-x86_64");
    if (exec.isEmpty())
      exec = "qemu-system-x86_64";
    String memory = props.getProperty(name + ".memory", "");
    String cpu = props.getProperty(name + ".cpu", "");
    String diskImage = props.getProperty(name + ".disk", "");
    String sshPort = props.getProperty(name + ".ssh", "");
    boolean useGraphics = Boolean.parseBoolean(props.getProperty(name + ".graphics", "true"));
    String additionalArgs = props.getProperty(name + ".args", "");

    StringBuilder commandBuilder = new StringBuilder(exec);

    if (!memory.isEmpty())
      commandBuilder.append(" -m ").append(memory);
    if (!cpu.isEmpty())
      commandBuilder.append(" -smp ").append(cpu);
    if (!diskImage.isEmpty())
      commandBuilder.append(" -hda ").append(diskImage);
    if (!sshPort.isEmpty())
      commandBuilder.append(" -nic user,hostfwd=tcp::").append(sshPort).append("-:22");
    if (!useGraphics)
      commandBuilder.append(" -nographic");
    if (!additionalArgs.isEmpty())
      commandBuilder.append(" ").append(additionalArgs);

    String command = commandBuilder.toString();
    System.out.println("Starting QEMU for " + name + " with command: " + command);

    try {
      ProcessBuilder processBuilder = new ProcessBuilder(command.split(" "));
      processBuilder.redirectErrorStream(true);
      Process p = processBuilder.start();
      activeProcesses.put(name, p);

      // Thread to consume output so the process buffer doesn't fill up and hang
      new Thread(() -> {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
          String line;
          while ((line = reader.readLine()) != null) {
            System.out.println("[QEMU " + name + "] " + line);
          }
        } catch (IOException ex) {
          // Ignore exceptions from closed streams
        }
      }).start();

      // Thread to monitor process exit
      new Thread(() -> {
        try {
          p.waitFor();
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
        Platform.runLater(this::refreshCards);
      }).start();

    } catch (IOException e) {
      e.printStackTrace();
      Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to start QEMU: " + e.getMessage());
      alert.show();
    }
  }

  private void stopQemu(String name) {
    Process p = activeProcesses.get(name);
    if (p != null && p.isAlive()) {
      System.out.println("Stopping QEMU for " + name);
      p.destroy();
    }
  }

  @Override
  public void stop() throws Exception {
    // Ensure all processes are destroyed when the application closes
    for (Process p : activeProcesses.values()) {
      if (p.isAlive()) {
        p.destroy();
      }
    }
    super.stop();
  }
}