package com.example.multitools.tools.pdf;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;

public class PdfRotateService {

    public List<Integer> getPageRotations(Path inputFile, String password) throws IOException {
        validateInput(inputFile);
        try (PDDocument document = Loader.loadPDF(inputFile.toFile(), password == null ? "" : password)) {
            List<Integer> rotations = new ArrayList<>(document.getNumberOfPages());
            for (PDPage page : document.getPages()) {
                rotations.add(normalizeRotation(page.getRotation()));
            }
            return rotations;
        }
    }

    public byte[] renderPagePreview(Path inputFile, int pageNumber, String password, Integer rotation)
            throws IOException {
        validateInput(inputFile);
        try (PDDocument document = Loader.loadPDF(inputFile.toFile(), password == null ? "" : password)) {
            if (pageNumber < 1 || pageNumber > document.getNumberOfPages()) {
                throw new IllegalArgumentException("Le numéro de page demandé est invalide.");
            }
            if (rotation != null) {
                document.getPage(pageNumber - 1).setRotation(validateRotation(rotation));
            }

            BufferedImage pageImage = new PDFRenderer(document)
                    .renderImageWithDPI(pageNumber - 1, 100, ImageType.RGB);
            try (ByteArrayOutputStream preview = new ByteArrayOutputStream()) {
                if (!ImageIO.write(pageImage, "png", preview)) {
                    throw new IOException("Impossible de générer l'aperçu de la page.");
                }
                return preview.toByteArray();
            }
        }
    }

    public void rotatePages(Path inputFile, Path outputFile, String password, Map<Integer, Integer> pageRotations)
            throws IOException {
        validateInput(inputFile);
        validateOutput(outputFile);
        if (pageRotations == null || pageRotations.isEmpty()) {
            throw new IllegalArgumentException("Aucune page n'a été pivotée.");
        }

        Path input = inputFile.toAbsolutePath().normalize();
        Path output = outputFile.toAbsolutePath().normalize();
        if (input.equals(output)) {
            throw new IllegalArgumentException("Le fichier de destination doit être différent du fichier source.");
        }

        Path temporaryOutput = Files.createTempFile(output.getParent(), "pdf-rotate-", ".pdf");
        try {
            try (PDDocument document = Loader.loadPDF(input.toFile(), password == null ? "" : password)) {
                int pageCount = document.getNumberOfPages();
                for (Map.Entry<Integer, Integer> entry : pageRotations.entrySet()) {
                    Integer pageNumber = entry.getKey();
                    Integer rotation = entry.getValue();
                    if (pageNumber == null || pageNumber < 1 || pageNumber > pageCount) {
                        throw new IllegalArgumentException("Le numéro d'une page à pivoter est invalide.");
                    }
                    document.getPage(pageNumber - 1).setRotation(validateRotation(rotation));
                }
                document.save(temporaryOutput.toFile());
            }

            try {
                Files.move(temporaryOutput, output,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporaryOutput, output, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryOutput);
        }
    }

    private void validateInput(Path inputFile) throws IOException {
        if (inputFile == null || !Files.isRegularFile(inputFile) || !Files.isReadable(inputFile)) {
            throw new IOException("Le fichier PDF source est introuvable ou illisible.");
        }
    }

    private void validateOutput(Path outputFile) {
        if (outputFile == null || outputFile.getFileName() == null
                || !outputFile.getFileName().toString().toLowerCase().endsWith(".pdf")) {
            throw new IllegalArgumentException("Choisissez un fichier de destination avec l'extension .pdf.");
        }
    }

    private int validateRotation(Integer rotation) {
        if (rotation == null) {
            throw new IllegalArgumentException("L'orientation d'une page est invalide.");
        }
        int normalized = normalizeRotation(rotation);
        if (normalized != 0 && normalized != 90 && normalized != 180 && normalized != 270) {
            throw new IllegalArgumentException("L'orientation d'une page doit être un multiple de 90 degrés.");
        }
        return normalized;
    }

    private int normalizeRotation(int rotation) {
        return Math.floorMod(rotation, 360);
    }
}
