package in.indiacitizen.reader;

import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

final class PersonalPdfStore {
    static final String GROUP = "My PDFs";
    private static final String PREFIX = "06 Personal PDFs/";
    private static final String NAME = "document.pdf";
    private static final String DETAILS = "details";
    private static final long MAX_BYTES = 512L * 1024 * 1024;
    private static final Pattern ID = Pattern.compile("[0-9a-f]{64}");
    private final File root;

    PersonalPdfStore(File root) {
        this.root = root;
    }

    static boolean isPersonalPath(String path) {
        if (path == null || !path.startsWith(PREFIX)) {
            return false;
        }
        String[] parts = path.substring(PREFIX.length()).split("/", -1);
        return parts.length == 2 && ID.matcher(parts[0]).matches() && NAME.equals(parts[1]);
    }

    File file(String path) {
        return new File(root, path.substring(PREFIX.length()));
    }

    Document info(String path) throws IOException {
        return read(file(path).getParentFile());
    }

    List<Document> documents() {
        List<Document> result = new ArrayList<>();
        File[] folders = root.listFiles((folder, name) -> ID.matcher(name).matches());
        if (folders != null) {
            for (File folder : folders) {
                try {
                    result.add(read(folder));
                } catch (IOException ignored) {
                    // Keep the rest of the library available if one entry is unreadable.
                }
            }
        }
        return result;
    }

    String add(InputStream input, String displayName) throws IOException {
        if (input == null || (!root.isDirectory() && !root.mkdirs())) {
            throw new IOException("No document or storage unavailable");
        }
        File staging = new File(root, ".incoming-" + UUID.randomUUID());
        if (!staging.mkdir()) {
            throw new IOException("Could not create import folder");
        }
        File pdf = new File(staging, NAME);
        File details = new File(staging, DETAILS);
        try {
            String id = copy(input, pdf);
            File destination = new File(root, id);
            if (destination.isDirectory()) {
                // The digest is also the tracker ID, so identical bytes keep their progress.
                return read(destination).path;
            }
            int pages = pageCount(pdf);
            String title = displayName.replaceFirst("(?i)\\.pdf$", "").trim();
            if (title.isEmpty()) {
                title = "Imported PDF";
            }
            try (DataOutputStream metadata = new DataOutputStream(new FileOutputStream(details))) {
                metadata.writeUTF(title.substring(0, Math.min(title.length(), 300)));
                metadata.writeInt(pages);
            }
            // Only digest-named directories are visible to the tracker. Publish the PDF and metadata together.
            if (!staging.renameTo(destination)) {
                throw new IOException("Could not install PDF");
            }
            return PREFIX + id + "/" + NAME;
        } finally {
            pdf.delete();
            details.delete();
            staging.delete();
        }
    }

    private static String copy(InputStream input, File pdf) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException("SHA-256 unavailable", unavailable);
        }
        long bytes = 0;
        byte[] buffer = new byte[64 * 1024];
        try (FileOutputStream output = new FileOutputStream(pdf)) {
            int count;
            while ((count = input.read(buffer)) != -1) {
                bytes += count;
                if (bytes > MAX_BYTES) {
                    throw new IOException("PDF exceeds import size limit");
                }
                output.write(buffer, 0, count);
                digest.update(buffer, 0, count);
            }
        }
        StringBuilder hash = new StringBuilder(64);
        for (byte value : digest.digest()) {
            hash.append(Character.forDigit((value & 0xff) >>> 4, 16));
            hash.append(Character.forDigit(value & 0xf, 16));
        }
        return hash.toString();
    }

    private static int pageCount(File pdf) throws IOException {
        ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer;
        try {
            renderer = new PdfRenderer(descriptor);
        } catch (IOException | RuntimeException error) {
            descriptor.close();
            throw error;
        }
        try (PdfRenderer opened = renderer) {
            int pages = opened.getPageCount();
            if (pages < 1) {
                throw new IOException("PDF has no pages");
            }
            return pages;
        }
    }

    private static Document read(File folder) throws IOException {
        if (!new File(folder, NAME).isFile()) {
            throw new IOException("PDF unavailable");
        }
        try (DataInputStream metadata = new DataInputStream(new FileInputStream(new File(folder, DETAILS)))) {
            String title = metadata.readUTF();
            int pages = metadata.readInt();
            if (pages < 1) {
                throw new IOException("Invalid PDF page count");
            }
            return new Document(PREFIX + folder.getName() + "/" + NAME, title, pages);
        }
    }

    static final class Document {
        final String path;
        final String title;
        final int pages;

        Document(String path, String title, int pages) {
            this.path = path;
            this.title = title;
            this.pages = pages;
        }
    }
}
