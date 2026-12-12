package com.studyon.notebook.text;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** PDFBox 로 쪽별 텍스트를 뽑는다 */
public final class PdfTextExtractor {

    /** 쪽당 평균 글자 수가 이보다 적으면 글자가 없는 스캔본으로 본다 */
    public static final int SCANNED_THRESHOLD = 40;

    private PdfTextExtractor() {
    }

    public record Extracted(List<String> pages, int charCount) {
        public boolean looksScanned() {
            return pages.isEmpty() || charCount / pages.size() < SCANNED_THRESHOLD;
        }
    }

    public static class UnreadablePdfException extends Exception {
        public UnreadablePdfException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static Extracted extract(byte[] pdf, int maxPages) throws UnreadablePdfException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            int pageCount = document.getNumberOfPages();
            if (pageCount > maxPages) {
                throw new UnreadablePdfException("PAGES:" + pageCount, null);
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<String> pages = new ArrayList<>(pageCount);
            int chars = 0;
            for (int p = 1; p <= pageCount; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String text = stripper.getText(document);
                pages.add(text);
                chars += text.strip().length();
            }
            return new Extracted(pages, chars);
        } catch (InvalidPasswordException e) {
            throw new UnreadablePdfException("ENCRYPTED", e);
        } catch (IOException e) {
            throw new UnreadablePdfException("INVALID", e);
        }
    }
}
