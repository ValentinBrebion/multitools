package com.example.multitools.tools.pdf;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PdfRotateServiceTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void returnsCurrentRotationOfEveryPage() throws Exception {
        Path input = temporaryFolder.newFile("input.pdf").toPath();
        try (PDDocument document = new PDDocument()) {
            PDPage firstPage = new PDPage(new PDRectangle(100, 100));
            firstPage.setRotation(90);
            document.addPage(firstPage);
            document.addPage(new PDPage(new PDRectangle(200, 200)));
            document.save(input.toFile());
        }

        List<Integer> rotations = new PdfRotateService().getPageRotations(input, null);

        assertEquals(List.of(90, 0), rotations);
    }

    @Test
    public void rotatesOnlySelectedPagesToAbsoluteOrientations() throws Exception {
        Path input = temporaryFolder.newFile("input.pdf").toPath();
        Path output = temporaryFolder.getRoot().toPath().resolve("output.pdf");
        try (PDDocument document = new PDDocument()) {
            PDPage firstPage = new PDPage(new PDRectangle(100, 100));
            firstPage.setRotation(90);
            document.addPage(firstPage);
            document.addPage(new PDPage(new PDRectangle(200, 200)));
            document.addPage(new PDPage(new PDRectangle(300, 300)));
            document.save(input.toFile());
        }

        new PdfRotateService().rotatePages(input, output, null, Map.of(1, 180, 3, 90));

        try (PDDocument result = Loader.loadPDF(output.toFile())) {
            assertEquals(3, result.getNumberOfPages());
            assertEquals(180, result.getPage(0).getRotation());
            assertEquals(0, result.getPage(1).getRotation());
            assertEquals(90, result.getPage(2).getRotation());
        }
    }

    @Test
    public void rendersPreviewWithRequestedRotation() throws Exception {
        Path input = temporaryFolder.newFile("preview.pdf").toPath();
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(new PDRectangle(100, 150)));
            document.save(input.toFile());
        }

        byte[] preview = new PdfRotateService().renderPagePreview(input, 1, null, 90);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(preview));

        assertTrue(image.getWidth() > image.getHeight());
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesEmptyRotationMap() throws Exception {
        Path input = temporaryFolder.newFile("input.pdf").toPath();
        Path output = temporaryFolder.getRoot().toPath().resolve("output.pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(input.toFile());
        }

        new PdfRotateService().rotatePages(input, output, null, Map.of());
    }
}
