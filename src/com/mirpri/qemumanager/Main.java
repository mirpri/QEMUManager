package com.mirpri.qemumanager;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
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
    Label title = new Label("QEMU Manager");
    title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    Button createInstanceBtn = new Button("New Instance");
    createInstanceBtn.setStyle("-fx-font-weight: bold; -fx-base: #2196f3; -fx-text-fill: white;");
    createInstanceBtn.setOnAction(e -> showCreateInstanceDialog());

    Button createButton = new Button("New Preset");
    createButton.setStyle("-fx-font-weight: bold; -fx-base: #4caf50; -fx-text-fill: white;");
    createButton.setOnAction(e -> showEditDialog(null));

    topBar.getChildren().addAll(title, spacer, createInstanceBtn, createButton);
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
      Label emptyLabel = new Label("No presets found. Click 'New Instance' or 'New Preset' to get started.");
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
      Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
      confirm.setTitle("Confirm Deletion");
      confirm.setHeaderText(null);
      VBox content = new VBox(10);
      content.getChildren().add(new Label("Are you sure you want to delete preset '" + name + "'?"));
      CheckBox deleteDiskCheckBox = new CheckBox("Also delete virtual disk (irreversible)");
      content.getChildren().add(deleteDiskCheckBox);
      confirm.getDialogPane().setContent(content);
      confirm.showAndWait().ifPresent(response -> {
        if (response == ButtonType.OK) {
          if (deleteDiskCheckBox.isSelected()) {
            deleteDiskImage(props.getProperty(name + ".disk"));
          }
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

  private void showCreateInstanceDialog() {
    Dialog<ButtonType> dialog = new Dialog<>();
    dialog.setTitle("Create New Instance");
    dialog.setHeaderText("Create a new virtual machine and a virtual hard disk.");

    GridPane grid = new GridPane();
    grid.setHgap(10);
    grid.setVgap(10);
    grid.setPadding(new Insets(20));

    TextField nameField = new TextField();
    nameField.setPromptText("ubuntu_vm");

    TextField execField = new TextField("qemu-system-x86_64");
    TextField memField = new TextField("4G");
    TextField cpuField = new TextField("2");

    TextField diskPathField = new TextField();
    diskPathField.setPromptText("path/to/disk.qcow2");
    Button browseDiskBtn = new Button("Browse");

    TextField diskSizeField = new TextField("20G");

    TextField isoPathField = new TextField();
    isoPathField.setPromptText("path/to/image.iso");
    Button browseIsoBtn = new Button("Browse");

    browseDiskBtn.setOnAction(e -> {
      DirectoryChooser directoryChooser = new DirectoryChooser();
      directoryChooser.setTitle("Select New Disk Location");
      File file = directoryChooser.showDialog(dialog.getOwner());
      if (file != null) {
        if (!nameField.getText().isEmpty()) {
          diskPathField
              .setText(file.getAbsolutePath() + "/" + nameField.getText().trim().replaceAll("\\s+", "_") + ".qcow2");
        } else {
          diskPathField.setText(file.getAbsolutePath() + "/disk.qcow2");
        }
      }
    });

    browseIsoBtn.setOnAction(e -> {
      javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
      fileChooser.setTitle("Select ISO Image");
      fileChooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("ISO Images", "*.iso"));
      File file = fileChooser.showOpenDialog(dialog.getOwner());
      if (file != null) {
        isoPathField.setText(file.getAbsolutePath());
      }
    });

    grid.add(new Label("Name:"), 0, 0);
    grid.add(nameField, 1, 0, 2, 1);
    grid.add(new Label("QEMU Executable:"), 0, 1);
    grid.add(execField, 1, 1, 2, 1);
    grid.add(new Label("Memory:"), 0, 2);
    grid.add(memField, 1, 2, 2, 1);
    grid.add(new Label("CPU Cores:"), 0, 3);
    grid.add(cpuField, 1, 3, 2, 1);
    grid.add(new Label("New Disk Path:"), 0, 4);
    grid.add(diskPathField, 1, 4);
    grid.add(browseDiskBtn, 2, 4);
    grid.add(new Label("Disk Size:"), 0, 5);
    grid.add(diskSizeField, 1, 5, 2, 1);
    grid.add(new Label("ISO Image (Install):"), 0, 6);
    grid.add(isoPathField, 1, 6);
    grid.add(browseIsoBtn, 2, 6);

    dialog.getDialogPane().setContent(grid);
    dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

    Node okButton = dialog.getDialogPane().lookupButton(ButtonType.OK);
    okButton.setDisable(true);

    javafx.beans.value.ChangeListener<String> validator = (obs, oldVal, newVal) -> {
      boolean disable = nameField.getText().trim().isEmpty() ||
          nameField.getText().contains(".") ||
          diskPathField.getText().trim().isEmpty() ||
          diskSizeField.getText().trim().isEmpty();
      okButton.setDisable(disable);
    };

    nameField.textProperty().addListener(validator);
    diskPathField.textProperty().addListener(validator);
    diskSizeField.textProperty().addListener(validator);

    dialog.setResultConverter(dialogButton -> {
      if (dialogButton == ButtonType.OK) {
        String name = nameField.getText().trim();
        String exec = execField.getText().trim();
        String mem = memField.getText().trim();
        String cpu = cpuField.getText().trim();
        String diskPath = diskPathField.getText().trim();
        String diskSize = diskSizeField.getText().trim();
        String isoPath = isoPathField.getText().trim();

        try {
          ProcessBuilder pb = new ProcessBuilder("qemu-img", "create", "-f", "qcow2", diskPath, diskSize);
          pb.redirectErrorStream(true);
          Process p = pb.start();
          p.waitFor();
          if (p.exitValue() != 0) {
            Platform.runLater(() -> {
              Alert alert = new Alert(Alert.AlertType.ERROR,
                  "Failed to create virtual hard disk. Check if qemu-img is in your PATH.");
              alert.showAndWait();
            });
            return null;
          }
        } catch (Exception e) {
          e.printStackTrace();
          Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Error creating virtual hard disk: " + e.getMessage());
            alert.showAndWait();
          });
          return null;
        }

        savePresetValues(name, exec, mem, cpu, diskPath, "", true, "", isoPath);
      }
      return null;
    });

    dialog.showAndWait();
    refreshCards();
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
      nameField.setPromptText("debian_vm");
    }

    TextField execField = new TextField();
    execField.setText("qemu-system-x86_64");
    execField.setPromptText("qemu-system-x86_64");
    TextField memField = new TextField("4G");
    memField.setPromptText("4G");
    TextField cpuField = new TextField("2");
    cpuField.setPromptText("2");

    TextField diskField = new TextField();
    diskField.setPromptText("/path/to/image.qcow2");
    Button browseDiskBtn = new Button("Browse");
    browseDiskBtn.setOnAction(e -> {
      javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
      fileChooser.setTitle("Select Disk Image");
      fileChooser.getExtensionFilters()
          .add(new javafx.stage.FileChooser.ExtensionFilter("Disk Images", "*.qcow2", "*.img", "*.*"));
      File file = fileChooser.showOpenDialog(dialog.getOwner());
      if (file != null)
        diskField.setText(file.getAbsolutePath());
    });

    Button resizeDiskBtn = new Button("Resize");
    resizeDiskBtn.setOnAction(e -> {
      String diskPath = diskField.getText().trim();
      if (diskPath.isEmpty() || !new File(diskPath).exists()) {
        Alert alert = new Alert(Alert.AlertType.WARNING, "Please select a valid existing disk image first.");
        alert.showAndWait();
        return;
      }

      TextInputDialog sizeDialog = new TextInputDialog("");
      sizeDialog.setTitle("Resize Disk");
      sizeDialog.setGraphic(null);
      sizeDialog.setHeaderText("Enter new size or amount to add (e.g. +10G, 50G):");
      sizeDialog.setContentText("Size:");

      sizeDialog.showAndWait().ifPresent(size -> {
        if (size.trim().isEmpty())
          return;
        try {
          ProcessBuilder pb = new ProcessBuilder("qemu-img", "resize", diskPath, size.trim());
          pb.redirectErrorStream(true);
          Process p = pb.start();

          BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()));
          StringBuilder output = new StringBuilder();
          String line;
          while ((line = reader.readLine()) != null) {
            output.append(line).append("\n");
          }
          p.waitFor();

          if (p.exitValue() == 0) {
            Alert alert = new Alert(Alert.AlertType.INFORMATION,
                "Disk resized successfully!\n" + output.toString().trim());
            alert.showAndWait();
          } else {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to resize disk:\n" + output.toString().trim());
            alert.showAndWait();
          }
        } catch (Exception ex) {
          ex.printStackTrace();
          Alert alert = new Alert(Alert.AlertType.ERROR, "Error resizing disk: " + ex.getMessage());
          alert.showAndWait();
        }
      });
    });

    TextField cdromField = new TextField();
    cdromField.setPromptText("/path/to/os.iso, empty for none");
    Button browseCdromBtn = new Button("Browse");
    browseCdromBtn.setOnAction(e -> {
      javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
      fileChooser.setTitle("Select CD-ROM ISO");
      fileChooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("ISO Images", "*.iso", "*.*"));
      File file = fileChooser.showOpenDialog(dialog.getOwner());
      if (file != null)
        cdromField.setText(file.getAbsolutePath());
    });

    TextField sshField = new TextField();
    sshField.setPromptText("2222, empty for none");
    CheckBox graphicsBox = new CheckBox("Enable GUI");
    graphicsBox.setSelected(true);
    TextField argsField = new TextField();
    argsField.setPromptText("-device e1000");

    if (presetName != null) {
      Properties props = loadAllProperties();
      execField.setText(props.getProperty(presetName + ".exec", "qemu-system-x86_64"));
      memField.setText(props.getProperty(presetName + ".memory", ""));
      cpuField.setText(props.getProperty(presetName + ".cpu", ""));
      diskField.setText(props.getProperty(presetName + ".disk", ""));
      cdromField.setText(props.getProperty(presetName + ".cdrom", ""));
      sshField.setText(props.getProperty(presetName + ".ssh", ""));
      graphicsBox.setSelected(Boolean.parseBoolean(props.getProperty(presetName + ".graphics", "true")));
      argsField.setText(props.getProperty(presetName + ".args", ""));
    }

    grid.add(new Label("Name:"), 0, 0);
    grid.add(nameField, 1, 0, 3, 1);
    grid.add(new Label("Executable:"), 0, 1);
    grid.add(execField, 1, 1, 3, 1);
    grid.add(new Label("Memory:"), 0, 2);
    grid.add(memField, 1, 2, 3, 1);
    grid.add(new Label("CPU Cores:"), 0, 3);
    grid.add(cpuField, 1, 3, 3, 1);

    grid.add(new Label("Disk Image:"), 0, 4);
    grid.add(diskField, 1, 4);
    grid.add(resizeDiskBtn, 2, 4);
    grid.add(browseDiskBtn, 3, 4);

    grid.add(new Label("CD-ROM (ISO):"), 0, 5);
    grid.add(cdromField, 1, 5, 2, 1);
    grid.add(browseCdromBtn, 3, 5);

    grid.add(new Label("SSH Port:"), 0, 6);
    grid.add(sshField, 1, 6, 3, 1);
    grid.add(new Label("Graphics:"), 0, 7);
    grid.add(graphicsBox, 1, 7, 3, 1);
    grid.add(new Label("Additional Args:"), 0, 8);
    grid.add(argsField, 1, 8, 3, 1);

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
              diskField.getText().trim(), sshField.getText().trim(), graphicsBox.isSelected(),
              argsField.getText().trim(), cdromField.getText().trim());
        }
      }
      return null;
    });

    dialog.showAndWait();
    refreshCards();
  }

  private void savePresetValues(String name, String exec, String mem, String cpu, String disk, String ssh,
      boolean graphics, String args, String cdrom) {
    Properties properties = loadAllProperties();
    properties.setProperty(name + ".exec", exec);
    properties.setProperty(name + ".memory", mem);
    properties.setProperty(name + ".cpu", cpu);
    properties.setProperty(name + ".disk", disk);
    properties.setProperty(name + ".ssh", ssh);
    properties.setProperty(name + ".graphics", String.valueOf(graphics));
    properties.setProperty(name + ".args", args);
    properties.setProperty(name + ".cdrom", cdrom);
    saveAllProperties(properties);
  }

  private void deletePreset(String name) {
    Properties properties = loadAllProperties();
    properties.remove(name + ".exec");
    properties.remove(name + ".memory");
    properties.remove(name + ".cpu");
    properties.remove(name + ".disk");
    properties.remove(name + ".cdrom");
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
    String cdromImage = props.getProperty(name + ".cdrom", "");
    String sshPort = props.getProperty(name + ".ssh", "");
    boolean useGraphics = Boolean.parseBoolean(props.getProperty(name + ".graphics", "true"));
    String additionalArgs = props.getProperty(name + ".args", "");

    java.util.List<String> commandList = new java.util.ArrayList<>();
    commandList.add(exec);

    if (!memory.isEmpty()) {
      commandList.add("-m");
      commandList.add(memory);
    }
    if (!cpu.isEmpty()) {
      commandList.add("-smp");
      commandList.add(cpu);
    }
    if (!diskImage.isEmpty()) {
      commandList.add("-hda");
      commandList.add(diskImage);
    }
    if (!cdromImage.isEmpty()) {
      commandList.add("-cdrom");
      commandList.add(cdromImage);
      commandList.add("-boot");
      commandList.add("d");
    }
    if (!sshPort.isEmpty()) {
      commandList.add("-nic");
      commandList.add("user,hostfwd=tcp::" + sshPort + "-:22");
    }
    if (!useGraphics) {
      commandList.add("-nographic");
    }
    if (!additionalArgs.isEmpty()) {
      commandList.addAll(java.util.Arrays.asList(additionalArgs.split(" ")));
    }

    System.out.println("Starting QEMU for " + name + " with command: " + String.join(" ", commandList));

    try {
      ProcessBuilder processBuilder = new ProcessBuilder(commandList);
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

  private void deleteDiskImage(String path) {
    if (path != null && !path.isEmpty()) {
      try {
        Files.deleteIfExists(Path.of(path));
      } catch (IOException e) {
        System.err.println("Failed to delete disk image: " + e.getMessage());
      }
    }
  }
}