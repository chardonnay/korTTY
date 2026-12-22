package de.kortty.ui;

import de.kortty.model.ServerConnection;
import de.kortty.model.StoredCredential;
import de.kortty.model.SSHKey;
import de.kortty.core.CredentialManager;
import de.kortty.core.SSHKeyManager;
import de.kortty.core.ConfigurationManager;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import net.lingala.zip4j.ZipFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.List;
import java.util.ArrayList;
import java.util.stream.Collectors;

/**
 * Dialog for importing connections with options.
 */
public class ConnectionImportDialog extends ThemeAwareDialog<ConnectionImportDialog.ImportResult> {
    
    private static final Logger logger = LoggerFactory.getLogger(ConnectionImportDialog.class);
    
    private final Stage owner;
    private final CredentialManager credentialManager;
    private final SSHKeyManager sshKeyManager;
    private final ConfigurationManager configManager;
    
    private final CheckBox importUsernameCheck;
    private final CheckBox importPasswordCheck;
    private final CheckBox importTunnelsCheck;
    private final CheckBox importJumpServerCheck;
    private final CheckBox replaceCredentialsCheck;
    private final ComboBox<StoredCredential> credentialCombo;
    private final CheckBox replaceSSHKeyCheck;
    private final ComboBox<SSHKey> sshKeyCombo;
    private final CheckBox filterGroupsCheck;
    private final ListView<String> groupListView;
    private final CheckBox assignToGroupCheck;
    private final ComboBox<String> targetGroupCombo;
    private final Button newGroupButton;
    private final TextField importPathField;
    private File selectedFile;
    private List<String> availableGroupsFromFile = new ArrayList<>();
    
    public static class ImportResult {
        public final File importFile;
        public final boolean importUsername;
        public final boolean importPassword;
        public final boolean importTunnels;
        public final boolean importJumpServer;
        public final boolean replaceCredentials;
        public final StoredCredential replacementCredential;
        public final boolean replaceSSHKey;
        public final SSHKey replacementSSHKey;
        public final boolean filterGroups;
        public final List<String> selectedGroups;
        public final boolean assignToGroup;
        public final String targetGroup;
        
        public ImportResult(File importFile,
                          boolean importUsername, boolean importPassword,
                          boolean importTunnels, boolean importJumpServer,
                          boolean replaceCredentials, StoredCredential replacementCredential,
                          boolean replaceSSHKey, SSHKey replacementSSHKey,
                          boolean filterGroups, List<String> selectedGroups,
                          boolean assignToGroup, String targetGroup) {
            this.importFile = importFile;
            this.importUsername = importUsername;
            this.importPassword = importPassword;
            this.importTunnels = importTunnels;
            this.importJumpServer = importJumpServer;
            this.replaceCredentials = replaceCredentials;
            this.replacementCredential = replacementCredential;
            this.replaceSSHKey = replaceSSHKey;
            this.replacementSSHKey = replacementSSHKey;
            this.filterGroups = filterGroups;
            this.selectedGroups = selectedGroups;
            this.assignToGroup = assignToGroup;
            this.targetGroup = targetGroup;
        }
    }
    
    public ConnectionImportDialog(Stage owner, CredentialManager credentialManager, 
                                 SSHKeyManager sshKeyManager, ConfigurationManager configManager) {
        this.owner = owner;
        this.credentialManager = credentialManager;
        this.sshKeyManager = sshKeyManager;
        this.configManager = configManager;
        
        setTitle(I18n.get("connImport.title"));
        setHeaderText(I18n.get("connImport.header"));
        initOwner(owner);
        initModality(Modality.WINDOW_MODAL);
        setResizable(true);
        
        // Create form
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));
        
        int row = 0;
        
        // Import path
        Label pathLabel = new Label(I18n.get("connImport.file"));
        importPathField = new TextField();
        importPathField.setEditable(false);
        importPathField.setPrefWidth(300);
        importPathField.setPromptText(I18n.get("connExport.selectFile"));
        
        Button browseButton = new Button(I18n.get("connEdit.browse"));
        browseButton.setOnAction(e -> selectImportFile());
        
        grid.add(pathLabel, 0, row);
        grid.add(importPathField, 1, row);
        grid.add(browseButton, 2, row++);
        
        // Section: Group filter
        Label groupFilterHeader = new Label(I18n.get("connImport.groupFilter"));
        groupFilterHeader.setStyle("-fx-font-weight: bold; -fx-font-size: 0.9231em;");
        grid.add(groupFilterHeader, 0, row++, 3, 1);
        
        filterGroupsCheck = new CheckBox(I18n.get("connImport.filterGroups"));
        filterGroupsCheck.setSelected(false);
        grid.add(filterGroupsCheck, 0, row++, 3, 1);
        
        Label groupListLabel = new Label(I18n.get("connImport.groupsFromFile"));
        groupListView = new ListView<>();
        groupListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        groupListView.setPrefHeight(100);
        groupListView.setPrefWidth(300);
        groupListView.setDisable(true);
        groupListView.setPlaceholder(new Label(I18n.get("connImport.selectFileToSeeGroups")));
        
        grid.add(groupListLabel, 0, row);
        grid.add(groupListView, 1, row++, 2, 1);
        
        Label groupFilterInfo = new Label(I18n.get("connImport.multiSelectInfo"));
        groupFilterInfo.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
        grid.add(groupFilterInfo, 0, row++, 3, 1);
        
        filterGroupsCheck.selectedProperty().addListener((obs, old, selected) -> {
            groupListView.setDisable(!selected);
        });
        
        // Section: Import options
        Label importHeader = new Label(I18n.get("connImport.options"));
        importHeader.setStyle("-fx-font-weight: bold; -fx-font-size: 0.9231em;");
        grid.add(importHeader, 0, row++, 3, 1);
        
        importUsernameCheck = new CheckBox(I18n.get("connImport.importUsername"));
        importUsernameCheck.setSelected(true);
        grid.add(importUsernameCheck, 0, row++, 3, 1);
        
        importPasswordCheck = new CheckBox(I18n.get("connImport.importPassword"));
        importPasswordCheck.setSelected(true);
        grid.add(importPasswordCheck, 0, row++, 3, 1);
        
        importTunnelsCheck = new CheckBox(I18n.get("connImport.importTunnels"));
        importTunnelsCheck.setSelected(true);
        grid.add(importTunnelsCheck, 0, row++, 3, 1);
        
        importJumpServerCheck = new CheckBox(I18n.get("connImport.importJumpServer"));
        importJumpServerCheck.setSelected(true);
        grid.add(importJumpServerCheck, 0, row++, 3, 1);
        
        // Section: Credential replacement
        Label credentialHeader = new Label(I18n.get("connImport.replaceCredentials"));
        credentialHeader.setStyle("-fx-font-weight: bold; -fx-font-size: 0.9231em;");
        grid.add(credentialHeader, 0, row++, 3, 1);
        
        replaceCredentialsCheck = new CheckBox(I18n.get("connImport.replaceWithCredentials"));
        replaceCredentialsCheck.setSelected(false);
        grid.add(replaceCredentialsCheck, 0, row++, 3, 1);
        
        Label credentialLabel = new Label(I18n.get("connImport.storedCredentials"));
        credentialCombo = new ComboBox<>();
        credentialCombo.setPromptText(I18n.get("connImport.selectCredentials"));
        credentialCombo.setPrefWidth(300);
        credentialCombo.setDisable(true);
        
        credentialCombo.setCellFactory(lv -> new ListCell<StoredCredential>() {
            @Override
            protected void updateItem(StoredCredential item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getName() + " (" + item.getUsername() + ")");
            }
        });
        credentialCombo.setButtonCell(new ListCell<StoredCredential>() {
            @Override
            protected void updateItem(StoredCredential item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getName() + " (" + item.getUsername() + ")");
            }
        });
        
        if (credentialManager != null) {
            credentialCombo.getItems().addAll(credentialManager.getAllCredentials());
        }
        
        grid.add(credentialLabel, 0, row);
        grid.add(credentialCombo, 1, row++, 2, 1);
        
        replaceCredentialsCheck.selectedProperty().addListener((obs, old, selected) -> {
            credentialCombo.setDisable(!selected);
        });
        
        // SSH Key replacement
        replaceSSHKeyCheck = new CheckBox(I18n.get("connImport.replaceWithSSHKey"));
        replaceSSHKeyCheck.setSelected(false);
        grid.add(replaceSSHKeyCheck, 0, row++, 3, 1);
        
        Label sshKeyLabel = new Label(I18n.get("connImport.storedSSHKeys"));
        sshKeyCombo = new ComboBox<>();
        sshKeyCombo.setPromptText(I18n.get("connImport.selectSSHKey"));
        sshKeyCombo.setPrefWidth(300);
        sshKeyCombo.setDisable(true);
        
        sshKeyCombo.setCellFactory(lv -> new ListCell<SSHKey>() {
            @Override
            protected void updateItem(SSHKey item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getName());
            }
        });
        sshKeyCombo.setButtonCell(new ListCell<SSHKey>() {
            @Override
            protected void updateItem(SSHKey item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getName());
            }
        });
        
        if (sshKeyManager != null) {
            sshKeyCombo.getItems().addAll(sshKeyManager.getAllKeys());
        }
        
        grid.add(sshKeyLabel, 0, row);
        grid.add(sshKeyCombo, 1, row++, 2, 1);
        
        replaceSSHKeyCheck.selectedProperty().addListener((obs, old, selected) -> {
            sshKeyCombo.setDisable(!selected);
        });
        
        // Section: Target group assignment
        Label targetGroupHeader = new Label(I18n.get("connImport.targetGroup"));
        targetGroupHeader.setStyle("-fx-font-weight: bold; -fx-font-size: 0.9231em;");
        grid.add(targetGroupHeader, 0, row++, 3, 1);
        
        assignToGroupCheck = new CheckBox(I18n.get("connImport.assignToGroup"));
        assignToGroupCheck.setSelected(false);
        grid.add(assignToGroupCheck, 0, row++, 3, 1);
        
        Label targetGroupLabel = new Label(I18n.get("connImport.targetGroup"));
        targetGroupCombo = new ComboBox<>();
        targetGroupCombo.setPromptText(I18n.get("connImport.selectGroup"));
        targetGroupCombo.setPrefWidth(200);
        targetGroupCombo.setEditable(false);
        targetGroupCombo.setDisable(true);
        
        // Populate with existing groups
        updateTargetGroupCombo();
        
        newGroupButton = new Button(I18n.get("connImport.newGroup"));
        newGroupButton.setDisable(true);
        newGroupButton.setOnAction(e -> createNewGroup());
        
        HBox targetGroupBox = new HBox(10, targetGroupCombo, newGroupButton);
        
        grid.add(targetGroupLabel, 0, row);
        grid.add(targetGroupBox, 1, row++, 2, 1);
        
        Label targetGroupInfo = new Label(I18n.get("connImport.targetGroupInfo"));
        targetGroupInfo.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
        grid.add(targetGroupInfo, 0, row++, 3, 1);
        
        assignToGroupCheck.selectedProperty().addListener((obs, old, selected) -> {
            targetGroupCombo.setDisable(!selected);
            newGroupButton.setDisable(!selected);
        });
        
        VBox content = new VBox(grid);
        getDialogPane().setContent(content);
        
        // Buttons
        ButtonType importButtonType = new ButtonType(I18n.get("connImport.import"), ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(importButtonType, ButtonType.CANCEL);
        
        Button importButton = (Button) getDialogPane().lookupButton(importButtonType);
        importButton.setDisable(true);
        
        // Enable import button only when file is selected
        importPathField.textProperty().addListener((obs, old, newVal) -> {
            importButton.setDisable(newVal == null || newVal.trim().isEmpty());
        });
        
        // Result converter
        setResultConverter(dialogButton -> {
            if (dialogButton == importButtonType && selectedFile != null) {
                // Validate credentials replacement
                if (replaceCredentialsCheck.isSelected() && credentialCombo.getValue() == null) {
                    showWarning(I18n.get("connImport.noCredentialsSelected"), 
                               I18n.get("connImport.selectCredentialsOrDisable"));
                    return null;
                }
                
                if (replaceSSHKeyCheck.isSelected() && sshKeyCombo.getValue() == null) {
                    showWarning(I18n.get("connImport.noSSHKeySelected"), 
                               I18n.get("connImport.selectSSHKeyOrDisable"));
                    return null;
                }
                
                // Validate group assignment
                if (assignToGroupCheck.isSelected() && 
                    (targetGroupCombo.getValue() == null || targetGroupCombo.getValue().trim().isEmpty())) {
                    showWarning(I18n.get("connImport.noGroupSelected"), 
                               I18n.get("connImport.selectGroupOrDisable"));
                    return null;
                }
                
                // Get selected groups for filtering
                List<String> selectedGroups = new ArrayList<>(groupListView.getSelectionModel().getSelectedItems());
                
                return new ImportResult(
                    selectedFile,
                    importUsernameCheck.isSelected(),
                    importPasswordCheck.isSelected(),
                    importTunnelsCheck.isSelected(),
                    importJumpServerCheck.isSelected(),
                    replaceCredentialsCheck.isSelected(),
                    credentialCombo.getValue(),
                    replaceSSHKeyCheck.isSelected(),
                    sshKeyCombo.getValue(),
                    filterGroupsCheck.isSelected(),
                    selectedGroups,
                    assignToGroupCheck.isSelected(),
                    targetGroupCombo.getValue()
                );
            }
            return null;
        });
    }
    
    private void selectImportFile() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(I18n.get("connImport.selectImportFile"));
        fileChooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("KorTTY-Dateien", "*.xml", "*.zip", "*.gpg"),
            new FileChooser.ExtensionFilter("XML-Dateien", "*.xml"),
            new FileChooser.ExtensionFilter("ZIP-Dateien", "*.zip"),
            new FileChooser.ExtensionFilter(I18n.get("connImport.gpgFiles"), "*.gpg"),
            new FileChooser.ExtensionFilter("MobaXterm (INI/Sessions)", "*.ini", "*.mxtsessions"),
            new FileChooser.ExtensionFilter("PuTTY Connection Manager (CSV)", "*.csv"),
            new FileChooser.ExtensionFilter("OpenSSH config", "config", "*.sshconfig", "*.conf"),
            new FileChooser.ExtensionFilter(I18n.get("connEdit.allFiles"), "*.*")
        );
        
        selectedFile = fileChooser.showOpenDialog(owner);
        if (selectedFile != null) {
            importPathField.setText(selectedFile.getAbsolutePath());
            loadGroupsFromFile();
        }
    }
    
    private void loadGroupsFromFile() {
        if (selectedFile == null) {
            return;
        }
        
        try {
            if (new de.kortty.persistence.importer.OpenSshConfigImporter().canImport(selectedFile.toPath())) {
                availableGroupsFromFile = new ArrayList<>(List.of(I18n.get("connImport.noGroup")));
                groupListView.getItems().setAll(availableGroupsFromFile);
                return;
            }
            // Extract/decrypt file to get XML if needed
            java.io.File actualXmlFile = extractOrDecryptFileForReading(selectedFile);
            
            // Read XML and extract groups
            jakarta.xml.bind.JAXBContext context = jakarta.xml.bind.JAXBContext.newInstance(
                de.kortty.persistence.XMLConnectionRepository.ConnectionsWrapper.class,
                ServerConnection.class,
                de.kortty.model.SSHTunnel.class,
                de.kortty.model.JumpServer.class,
                de.kortty.model.AuthMethod.class,
                de.kortty.model.TunnelType.class,
                de.kortty.model.TerminalLogConfig.class,
                de.kortty.model.TerminalLogConfig.LogFormat.class,
                de.kortty.model.SessionJournalConfig.class
            );
            
            jakarta.xml.bind.Unmarshaller unmarshaller = context.createUnmarshaller();
            de.kortty.persistence.XMLConnectionRepository.ConnectionsWrapper wrapper = 
                (de.kortty.persistence.XMLConnectionRepository.ConnectionsWrapper) 
                unmarshaller.unmarshal(actualXmlFile);
            
            // Extract unique groups
            availableGroupsFromFile = wrapper.getConnections().stream()
                .map(ServerConnection::getGroup)
                .filter(g -> g != null && !g.trim().isEmpty())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
            
            // Add "(keine Gruppe)" for connections without group
            boolean hasConnectionsWithoutGroup = wrapper.getConnections().stream()
                .anyMatch(c -> c.getGroup() == null || c.getGroup().trim().isEmpty());
            
            if (hasConnectionsWithoutGroup) {
                availableGroupsFromFile.add(0, I18n.get("connImport.noGroup"));
            }
            
            groupListView.getItems().clear();
            groupListView.getItems().addAll(availableGroupsFromFile);
            
        } catch (Exception e) {
            // Silently fail - groups will be empty, user can still import
            groupListView.getItems().clear();
            availableGroupsFromFile.clear();
        }
    }
    
    /**
     * Extracts or decrypts a file (ZIP/GPG) to get the actual XML file for reading.
     * Returns the original file if it's already XML.
     */
    private java.io.File extractOrDecryptFileForReading(java.io.File file) throws Exception {
        String fileName = file.getName().toLowerCase();
        java.nio.file.Path tempFile = null;
        
        try {
            // Handle GPG-encrypted files
            if (fileName.endsWith(".gpg")) {
                // Decrypt GPG file first
                tempFile = java.nio.file.Files.createTempFile("kortty-read-", ".zip");
                
                ProcessBuilder pb = new ProcessBuilder(
                    "gpg",
                    "--batch",
                    "--yes",
                    "--no-tty",
                    "--quiet",
                    "--decrypt",
                    "--output", tempFile.toString(),
                    file.getAbsolutePath()
                );
                
                pb.redirectErrorStream(true);
                String osName = System.getProperty("os.name").toLowerCase();
                java.io.File nullFile = new java.io.File(osName.contains("win") ? "NUL" : "/dev/null");
                pb.redirectInput(java.lang.ProcessBuilder.Redirect.from(nullFile));
                
                java.lang.Process process = pb.start();
                
                StringBuilder output = new StringBuilder();
                try (java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        output.append(line).append("\n");
                    }
                }
                
                int exitCode = process.waitFor();
                if (exitCode != 0) {
                    throw new Exception(I18n.get("connImport.gpgDecryptFailed") + output.toString());
                }
                
                file = tempFile.toFile();
            }
            
            // Handle ZIP files
            if (fileName.endsWith(".zip") || (fileName.endsWith(".gpg") && tempFile != null)) {
                java.nio.file.Path zipPath = file.toPath();
                
                net.lingala.zip4j.ZipFile zipFile = new net.lingala.zip4j.ZipFile(zipPath.toFile());
                
                // Check if ZIP is password protected
                if (zipFile.isEncrypted()) {
                    // For group loading, we can't ask for password yet, so skip
                    throw new Exception(I18n.get("connImport.zipPasswordProtected"));
                }
                
                // Extract to temp directory
                java.nio.file.Path extractDir = java.nio.file.Files.createTempDirectory("kortty-read-extract-");
                
                zipFile.extractAll(extractDir.toString());
                
                // Find XML file in extracted directory
                java.util.List<java.nio.file.Path> xmlFiles = java.nio.file.Files.walk(extractDir)
                    .filter(p -> p.toString().toLowerCase().endsWith(".xml"))
                    .collect(java.util.stream.Collectors.toList());
                
                if (xmlFiles.isEmpty()) {
                    throw new Exception(I18n.get("connImport.noXmlInZip"));
                }
                
                return xmlFiles.get(0).toFile();
            }
            
            // Plain XML file
            return file;
            
        } catch (Exception e) {
            if (tempFile != null) {
                java.nio.file.Files.deleteIfExists(tempFile);
            }
            throw e;
        }
    }
    
    private void updateTargetGroupCombo() {
        targetGroupCombo.getItems().clear();
        
        // Get all existing groups from configuration
        if (configManager != null) {
            List<String> existingGroups = configManager.getConnections().stream()
                .map(ServerConnection::getGroup)
                .filter(g -> g != null && !g.trim().isEmpty())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
            
            targetGroupCombo.getItems().addAll(existingGroups);
        }
    }
    
    private void createNewGroup() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle(I18n.get("group.new"));
        dialog.setHeaderText(I18n.get("connImport.createGroupHeader"));
        dialog.setContentText(I18n.get("group.name"));
        
        dialog.showAndWait().ifPresent(groupName -> {
            if (groupName != null && !groupName.trim().isEmpty()) {
                targetGroupCombo.getItems().add(groupName);
                targetGroupCombo.setValue(groupName);
            }
        });
    }
    
    private void showWarning(String header, String content) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(I18n.get("connImport.warning"));
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }
}
