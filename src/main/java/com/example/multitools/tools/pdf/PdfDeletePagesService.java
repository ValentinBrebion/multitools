package com.example.multitools.tools.pdf;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.rendering.ImageType;

import javax.imageio.ImageIO;

public class PdfDeletePagesService {

    public byte[] renderPagePreview(Path inputFile, int pageNumber, String password) throws IOException {
        validateInput(inputFile);
        try (PDDocument document = Loader.loadPDF(inputFile.toFile(), password == null ? "" : password)) {
            if (pageNumber < 1 || pageNumber > document.getNumberOfPages()) {
                throw new IllegalArgumentException("Le numéro de page demandé est invalide.");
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

    public int getPageCount(Path inputFile, String password) throws IOException {
        validateInput(inputFile);
        try (PDDocument document = Loader.loadPDF(inputFile.toFile(), password == null ? "" : password)) {
            return document.getNumberOfPages();
        }
    }

    public void deletePages(Path inputFile, Path outputFile, String password, Set<Integer> pageNumbers)
            throws IOException {
        validateInput(inputFile);
        if (outputFile == null || outputFile.getFileName() == null
                || !outputFile.getFileName().toString().toLowerCase().endsWith(".pdf")) {
            throw new IllegalArgumentException("Choisissez un fichier de destination avec l'extension .pdf.");
        }
        if (pageNumbers == null || pageNumbers.isEmpty()) {
            throw new IllegalArgumentException("Sélectionnez au moins une page à supprimer.");
        }

        Path input = inputFile.toAbsolutePath().normalize();
        Path output = outputFile.toAbsolutePath().normalize();
        if (input.equals(output)) {
            throw new IllegalArgumentException("Le fichier de destination doit être différent du fichier source.");
        }

        Path temporaryOutput = Files.createTempFile(output.getParent(), "pdf-delete-pages-", ".pdf");
        try {
            try (PDDocument document = Loader.loadPDF(input.toFile(), password == null ? "" : password)) {
                int pageCount = document.getNumberOfPages();
                for (Integer pageNumber : pageNumbers) {
                    if (pageNumber == null || pageNumber < 1 || pageNumber > pageCount) {
                        throw new IllegalArgumentException("Le numéro d'une page sélectionnée est invalide.");
                    }
                }
                if (pageNumbers.size() >= pageCount) {
                    throw new IllegalArgumentException("Un PDF doit conserver au moins une page.");
                }

                pageNumbers.stream()
                        .sorted((first, second) -> Integer.compare(second, first))
                        .forEach(pageNumber -> document.getPages().remove(pageNumber - 1));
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
}
