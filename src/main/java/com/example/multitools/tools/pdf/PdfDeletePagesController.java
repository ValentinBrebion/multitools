package com.example.multitools.tools.pdf;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.example.multitools.core.NavigationManager;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.collections.ListChangeListener;
import javafx.stage.FileChooser;

public class PdfDeletePagesController {

    @FXML
    private Button chooseButton;
    @FXML
    private Button deleteButton;
    @FXML
    private ListView<Integer> pageList;
    @FXML
    private ImageView previewImage;
    @FXML
    private PasswordField passwordField;
    @FXML
    private ProgressIndicator progressIndicator;
    @FXML
    private Label fileLabel;
    @FXML
    private Label statusLabel;
    @FXML
    private Label previewStatusLabel;
    @FXML
    private Label previewPageLabel;

    private Path inputFile;
    private Task<byte[]> previewTask;
    private int previewRequestId;
    private boolean busy;

    @FXML
    private void initialize() {
        pageList.getSelectionModel().setSelectionMode(javafx.scene.control.SelectionMode.MULTIPLE);
        pageList.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldPage, newPage) -> {
                    updateDeleteButton();
                    showPagePreview(newPage);
                });
        pageList.getSelectionModel().getSelectedIndices().addListener(
                (ListChangeListener<Integer>) change -> {
                    pageList.refresh();
                    updateDeleteButton();
                });
        pageList.setCellFactory(list -> new ListCell<>() {
            private final CheckBox pageCheckBox = new CheckBox();

            {
                pageCheckBox.setFocusTraversable(false);
                pageCheckBox.setOnAction(event -> {
                    int index = getIndex();
                    if (index >= 0 && index < list.getItems().size()) {
                        if (pageCheckBox.isSelected()) {
                            list.getSelectionModel().select(index);
                        } else {
                            list.getSelectionModel().clearSelection(index);
                        }
                    }
                });
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            }

            @Override
            protected void updateItem(Integer pageNumber, boolean empty) {
                super.updateItem(pageNumber, empty);
                if (empty || pageNumber == null) {
                    setGraphic(null);
                } else {
                    pageCheckBox.setText("Page " + pageNumber);
                    pageCheckBox.setSelected(list.getSelectionModel().isSelected(getIndex()));
                    setGraphic(pageCheckBox);
                }
            }
        });
        updateDeleteButton();
    }

    @FXML
    private void choosePdf() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Sélectionner un fichier PDF");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Documents PDF", "*.pdf", "*.PDF"));
        File selectedFile = chooser.showOpenDialog(NavigationManager.getInstance().getPrimaryStage());
        if (selectedFile == null) {
            return;
        }

        inputFile = selectedFile.toPath();
        fileLabel.setText(inputFile.getFileName().toString());
        pageList.getItems().clear();
        previewImage.setImage(null);
        previewPageLabel.setText("");
        previewStatusLabel.setText("Sélectionnez une page pour l'afficher.");
        updateDeleteButton();
        loadPages();
    }

    @FXML
    private void loadPages() {
        if (inputFile == null) {
            showError("Sélectionnez d'abord un fichier PDF.");
            return;
        }

        Path selectedInput = inputFile;
        String password = passwordField.getText();
        setBusy(true);
        statusLabel.setText("Lecture du document PDF...");

        Task<Integer> pageCountTask = new Task<>() {
            @Override
            protected Integer call() throws Exception {
                return new PdfDeletePagesService().getPageCount(selectedInput, password);
            }
        };
        pageCountTask.setOnSucceeded(event -> {
            setBusy(false);
            pageList.getItems().setAll(IntStream.rangeClosed(1, pageCountTask.getValue())
                    .boxed().collect(Collectors.toList()));
            statusLabel.setText(pageList.getItems().size() + " page(s). Sélectionnez celles à supprimer.");
            if (!pageList.getItems().isEmpty()) {
                pageList.getSelectionModel().selectFirst();
            }
            updateDeleteButton();
        });
        pageCountTask.setOnFailed(event -> {
            setBusy(false);
            Throwable error = pageCountTask.getException();
            showError("Impossible de lire le PDF : "
                    + (error == null ? "erreur inconnue" : error.getMessage()));
        });
        Thread thread = new Thread(pageCountTask, "pdf-delete-pages-load");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void deleteSelectedPages() {
        if (inputFile == null || pageList.getSelectionModel().getSelectedItems().isEmpty()) {
            showError("Sélectionnez au moins une page à supprimer.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Enregistrer le PDF modifié");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Document PDF", "*.pdf"));
        chooser.setInitialFileName("document-sans-pages.pdf");
        File destination = chooser.showSaveDialog(NavigationManager.getInstance().getPrimaryStage());
        if (destination == null) {
            return;
        }

        Path output = destination.toPath();
        if (!output.getFileName().toString().toLowerCase().endsWith(".pdf")) {
            output = output.resolveSibling(output.getFileName() + ".pdf");
        }
        Path selectedInput = inputFile;
        Path finalOutput = output;
        String password = passwordField.getText();
        Set<Integer> selectedPages = pageList.getSelectionModel().getSelectedItems().stream()
                .collect(Collectors.toSet());

        setBusy(true);
        statusLabel.setText("Suppression des pages...");
        Task<Void> deleteTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                new PdfDeletePagesService().deletePages(selectedInput, finalOutput, password, selectedPages);
                return null;
            }
        };
        deleteTask.setOnSucceeded(event -> {
            setBusy(false);
            statusLabel.setText("Fichier enregistré : " + finalOutput.getFileName());
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Suppression de pages");
            alert.setHeaderText("Opération terminée");
            alert.setContentText("Le fichier a été enregistré ici :\n" + finalOutput);
            alert.showAndWait();
        });
        deleteTask.setOnFailed(event -> {
            setBusy(false);
            Throwable error = deleteTask.getException();
            showError("Impossible de supprimer les pages : "
                    + (error == null ? "erreur inconnue" : error.getMessage()));
        });
        Thread thread = new Thread(deleteTask, "pdf-delete-pages");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void handleBack() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/pdf/pdf.fxml"));
            Parent root = loader.load();
            NavigationManager.getInstance().navigateTo(root);
        } catch (Exception e) {
            showError("Impossible de revenir au menu PDF : " + e.getMessage());
        }
    }

    private void updateDeleteButton() {
        deleteButton.setDisable(busy || inputFile == null
                || pageList.getSelectionModel().getSelectedItems().isEmpty());
    }

    private void showPagePreview(Integer pageNumber) {
        previewRequestId++;
        if (previewTask != null) {
            previewTask.cancel();
            previewTask = null;
        }
        previewImage.setImage(null);
        if (pageNumber == null || inputFile == null) {
            previewPageLabel.setText("");
            previewStatusLabel.setText("Sélectionnez une page pour l'afficher.");
            return;
        }

        int requestId = previewRequestId;
        Path selectedInput = inputFile;
        String password = passwordField.getText();
        previewPageLabel.setText("Page " + pageNumber);
        previewStatusLabel.setText("Génération de l'aperçu...");

        Task<byte[]> task = new Task<>() {
            @Override
            protected byte[] call() throws Exception {
                return new PdfDeletePagesService().renderPagePreview(selectedInput, pageNumber, password);
            }
        };
        previewTask = task;
        task.setOnSucceeded(event -> {
            if (requestId == previewRequestId) {
                previewImage.setImage(new Image(new ByteArrayInputStream(task.getValue())));
                previewStatusLabel.setText("");
            }
        });
        task.setOnFailed(event -> {
            if (requestId == previewRequestId) {
                Throwable error = task.getException();
                previewStatusLabel.setText("Aperçu indisponible : "
                        + (error == null ? "erreur inconnue" : error.getMessage()));
            }
        });
        Thread thread = new Thread(task, "pdf-delete-pages-preview");
        thread.setDaemon(true);
        thread.start();
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        chooseButton.setDisable(busy);
        pageList.setDisable(busy);
        passwordField.setDisable(busy);
        progressIndicator.setVisible(busy);
        progressIndicator.setManaged(busy);
        updateDeleteButton();
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setTitle("Suppression de pages");
        alert.setHeaderText("Une erreur est survenue");
        alert.showAndWait();
    }
}
