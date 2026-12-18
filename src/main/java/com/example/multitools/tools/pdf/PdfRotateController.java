package com.example.multitools.tools.pdf;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.example.multitools.core.NavigationManager;
import javafx.collections.ListChangeListener;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.stage.FileChooser;

public class PdfRotateController {

    @FXML
    private Button chooseButton;
    @FXML
    private Button loadButton;
    @FXML
    private Button selectAllButton;
    @FXML
    private Button clearSelectionButton;
    @FXML
    private Button applyRotationButton;
    @FXML
    private Button saveButton;
    @FXML
    private ListView<Integer> pageList;
    @FXML
    private ImageView previewImage;
    @FXML
    private PasswordField passwordField;
    @FXML
    private ProgressIndicator progressIndicator;
    @FXML
    private ComboBox<Integer> angleChoice;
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
    private final Map<Integer, Integer> originalRotations = new HashMap<>();
    private final Map<Integer, Integer> pageRotations = new HashMap<>();

    @FXML
    private void initialize() {
        pageList.getSelectionModel().setSelectionMode(javafx.scene.control.SelectionMode.MULTIPLE);
        pageList.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldPage, newPage) -> {
                    updateActionButtons();
                    showPagePreview(newPage);
                });
        pageList.getSelectionModel().getSelectedIndices().addListener(
                (ListChangeListener<Integer>) change -> {
                    pageList.refresh();
                    updateActionButtons();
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
                    int rotation = pageRotations.getOrDefault(pageNumber,
                            originalRotations.getOrDefault(pageNumber, 0));
                    pageCheckBox.setText("Page " + pageNumber + " — " + rotation + "°");
                    pageCheckBox.setSelected(list.getSelectionModel().isSelected(getIndex()));
                    setGraphic(pageCheckBox);
                }
            }
        });
        angleChoice.getItems().setAll(90, 180, 270);
        angleChoice.getSelectionModel().selectFirst();
        updateActionButtons();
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
        clearLoadedPages();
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

        Task<List<Integer>> pageTask = new Task<>() {
            @Override
            protected List<Integer> call() throws Exception {
                return new PdfRotateService().getPageRotations(selectedInput, password);
            }
        };
        pageTask.setOnSucceeded(event -> {
            setBusy(false);
            List<Integer> rotations = pageTask.getValue();
            int pageCount = rotations == null ? 0 : rotations.size();
            originalRotations.clear();
            pageRotations.clear();
            for (int pageNumber = 1; pageNumber <= pageCount; pageNumber++) {
                originalRotations.put(pageNumber, rotations.get(pageNumber - 1));
            }
            pageList.getItems().setAll(IntStream.rangeClosed(1, pageCount)
                    .boxed().collect(Collectors.toList()));
            statusLabel.setText(pageCount + " page(s). Cochez celles à pivoter.");
            if (!pageList.getItems().isEmpty()) {
                pageList.getSelectionModel().selectFirst();
            }
            updateActionButtons();
        });
        pageTask.setOnFailed(event -> {
            setBusy(false);
            Throwable error = pageTask.getException();
            showError("Impossible de lire le PDF : "
                    + (error == null ? "erreur inconnue" : error.getMessage()));
        });
        Thread thread = new Thread(pageTask, "pdf-rotate-load");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void selectAllPages() {
        if (!pageList.getItems().isEmpty()) {
            pageList.getSelectionModel().selectAll();
        }
    }

    @FXML
    private void clearSelection() {
        pageList.getSelectionModel().clearSelection();
    }

    @FXML
    private void applyRotationToSelected() {
        if (inputFile == null || pageList.getSelectionModel().getSelectedItems().isEmpty()) {
            showError("Cochez au moins une page à pivoter.");
            return;
        }
        Integer angle = angleChoice.getValue();
        if (angle == null) {
            showError("Choisissez un angle de rotation.");
            return;
        }

        List<Integer> selectedPages = pageList.getSelectionModel().getSelectedItems().stream()
                .collect(Collectors.toList());
        for (Integer pageNumber : selectedPages) {
            int originalRotation = originalRotations.getOrDefault(pageNumber, 0);
            int currentRotation = pageRotations.getOrDefault(pageNumber, originalRotation);
            int rotated = Math.floorMod(currentRotation + angle, 360);
            if (rotated == originalRotation) {
                pageRotations.remove(pageNumber);
            } else {
                pageRotations.put(pageNumber, rotated);
            }
        }

        pageList.refresh();
        statusLabel.setText("Angle appliqué à " + selectedPages.size() + " page(s). "
                + pageRotations.size() + " page(s) modifiée(s).");
        showPagePreview(pageList.getSelectionModel().getSelectedItem());
        updateActionButtons();
    }

    @FXML
    private void savePdf() {
        if (inputFile == null) {
            showError("Sélectionnez un fichier PDF à pivoter.");
            return;
        }
        if (pageRotations.isEmpty()) {
            showError("Aucune page n'a été pivotée. Cochez des pages, choisissez un angle et appliquez-le.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Enregistrer le PDF pivoté");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Document PDF", "*.pdf"));
        String baseName = inputFile.getFileName().toString()
                .replaceFirst("(?i)\\.pdf$", "");
        chooser.setInitialFileName(baseName + "-pivote.pdf");
        File destination = chooser.showSaveDialog(NavigationManager.getInstance().getPrimaryStage());
        if (destination == null) {
            return;
        }

        Path output = destination.toPath();
        if (!output.getFileName().toString().toLowerCase().endsWith(".pdf")) {
            output = output.resolveSibling(output.getFileName() + ".pdf");
        }

        Path source = inputFile;
        Path target = output;
        String password = passwordField.getText();
        Map<Integer, Integer> rotations = new HashMap<>(pageRotations);
        setBusy(true);
        statusLabel.setText("Enregistrement du PDF pivoté...");

        Task<Void> saveTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                new PdfRotateService().rotatePages(source, target, password, rotations);
                return null;
            }
        };
        saveTask.setOnSucceeded(event -> {
            setBusy(false);
            statusLabel.setText("PDF enregistré : " + target.getFileName());
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Rotation PDF");
            alert.setHeaderText("PDF enregistré");
            alert.setContentText("Le document a été enregistré ici :\n" + target);
            alert.showAndWait();
        });
        saveTask.setOnFailed(event -> {
            setBusy(false);
            Throwable error = saveTask.getException();
            showError("Impossible d'enregistrer le PDF pivoté : "
                    + (error == null ? "erreur inconnue" : error.getMessage()));
        });
        Thread thread = new Thread(saveTask, "pdf-rotate-save");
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

    private void clearLoadedPages() {
        pageList.getItems().clear();
        pageList.getSelectionModel().clearSelection();
        originalRotations.clear();
        pageRotations.clear();
        previewImage.setImage(null);
        previewPageLabel.setText("");
        previewStatusLabel.setText("Sélectionnez une page pour l'afficher.");
        statusLabel.setText("");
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

        Integer rotation = pageRotations.get(pageNumber);
        int displayedRotation = rotation != null ? rotation
                : originalRotations.getOrDefault(pageNumber, 0);
        int requestId = previewRequestId;
        Path selectedInput = inputFile;
        String password = passwordField.getText();
        previewPageLabel.setText("Page " + pageNumber + " — " + displayedRotation + "°");
        previewStatusLabel.setText("Génération de l'aperçu...");

        Task<byte[]> task = new Task<>() {
            @Override
            protected byte[] call() throws Exception {
                return new PdfRotateService().renderPagePreview(selectedInput, pageNumber, password, rotation);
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
        Thread thread = new Thread(task, "pdf-rotate-preview");
        thread.setDaemon(true);
        thread.start();
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateActionButtons();
    }

    private void updateActionButtons() {
        boolean hasPages = !pageList.getItems().isEmpty();
        boolean hasSelection = !pageList.getSelectionModel().getSelectedItems().isEmpty();
        chooseButton.setDisable(busy);
        loadButton.setDisable(busy || inputFile == null);
        pageList.setDisable(busy);
        passwordField.setDisable(busy);
        angleChoice.setDisable(busy);
        selectAllButton.setDisable(busy || !hasPages);
        clearSelectionButton.setDisable(busy || !hasSelection);
        applyRotationButton.setDisable(busy || !hasSelection || angleChoice.getValue() == null);
        saveButton.setDisable(busy || inputFile == null || pageRotations.isEmpty());
        progressIndicator.setVisible(busy);
        progressIndicator.setManaged(busy);
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.setTitle("Rotation PDF");
        alert.setHeaderText("Une erreur est survenue");
        alert.showAndWait();
    }
}
