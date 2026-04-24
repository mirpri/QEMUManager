# QEMU Manager

A cross-platform GUI QEMU manager written in JavaFX.

![alt text](screenshot.png)

## Cross-Platform Compatibility
This application works on **Windows, macOS, and Linux**. Since it is written in Java and interacts with the command line using standard operations, it is completely platform-independent.

### Requirements
To run QEMU Manager successfully on any operating system, you need the following installed and added to your system's `PATH`:

1. **Java**: JDK 11 or higher (with JavaFX).
2. **QEMU**: The QEMU emulation software must be installed on your machine.
   - **Windows:** Download from the [QEMU official website](https://www.qemu.org/download/#windows) and add the installation folder to your system `PATH` environment variables. Or `scoop install qemu`.
   - **macOS:** `brew install qemu`
   - **Linux (Debian/Ubuntu):** `sudo apt install qemu-system-x86 qemu-utils`
   
Make sure `qemu-system-x86_64` and `qemu-img` are accessible from your terminal or command prompt.

## Features
*   **Create New Instances**: Guided GUI to easily create a new Virtual Hard Disk (`.qcow2`) and attach an OS installation ISO.
*   **Manage Presets**: Save and easily tweak RAM, CPU cores, Disk Images, CD-ROMs, and SSH port forwarding for your VMs.
*   **Resize Disks**: Resize existing QCOW2 virtual hard disks with a single click.
*   **One-Click Run**: Start and stop VMs directly from the dashboard.