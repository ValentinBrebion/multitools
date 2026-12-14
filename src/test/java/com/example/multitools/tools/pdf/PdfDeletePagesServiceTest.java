package com.example.multitools.tools.pdf;

import java.nio.file.Path;
import java.util.Set;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;

public class PdfDeletePagesServiceTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void deletesSelectedPagesAndKeepsRemainingPageOrder() throws Exception {
        Path input = temporaryFolder.newFile("input.pdf").toPath();
        Path output = temporaryFolder.getRoot().toPath().resolve("output.pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(new PDRectangle(100, 100)));
            document.addPage(new PDPage(new PDRectangle(200, 200)));
            document.addPage(new PDPage(new PDRectangle(300, 300)));
            document.save(input.toFile());
        }

        new PdfDeletePagesService().deletePages(input, output, null, Set.of(1, 3));

        try (PDDocument result = Loader.loadPDF(output.toFile())) {
            assertEquals(1, result.getNumberOfPages());
            assertEquals(200, result.getPage(0).getMediaBox().getWidth(), 0.01);
        }
    }

    @Test
    public void rendersSelectedPagePreviewAsPng() throws Exception {
        Path input = temporaryFolder.newFile("preview.pdf").toPath();
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(new PDRectangle(100, 150)));
            document.save(input.toFile());
        }

        byte[] preview = new PdfDeletePagesService().renderPagePreview(input, 1, null);

        assertEquals(208, ImageIO.read(new ByteArrayInputStream(preview)).getHeight());
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesToDeleteEveryPage() throws Exception {
        Path input = temporaryFolder.newFile("input.pdf").toPath();
        Path output = temporaryFolder.getRoot().toPath().resolve("output.pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(input.toFile());
        }

        new PdfDeletePagesService().deletePages(input, output, null, Set.of(1));
    }
}
