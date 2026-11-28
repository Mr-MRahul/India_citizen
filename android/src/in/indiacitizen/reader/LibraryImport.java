package in.indiacitizen.reader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class LibraryImport {
    private static final long MAX_TOTAL_BYTES = 512L * 1024 * 1024;

    private LibraryImport() {}

    static boolean isReadingPath(String path) {
        // Both ZIP entries and local reader links use this allowlist.
        if (path == null || path.indexOf('\\') >= 0 || !path.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return false;
        }
        String[] segments = path.split("/");
        if (segments.length < 2 || segments.length > 5) {
            return false;
        }
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment) || segment.indexOf(':') >= 0) {
                return false;
            }
        }
        switch (segments[0]) {
            case "01 Books":
            case "02 Constitution and voting":
            case "03 Everyday law and rights":
            case "04 Taxes and money":
            case "05 Additional PDFs":
                return true;
            default:
                return false;
        }
    }

    static int unpack(InputStream input, File filesDir) throws IOException {
        if (input == null) {
            throw new IOException("Archive unavailable");
        }
        File staging = new File(filesDir, "library-incoming");
        File library = new File(filesDir, "library");
        File backup = new File(filesDir, "library-previous");
        // Recover the previous import if the app stopped between the two directory renames.
        if (!library.exists() && backup.exists() && !backup.renameTo(library)) {
            throw new IOException("Could not recover previous library");
        }
        deleteTree(staging);
        deleteTree(backup);
        if (!staging.mkdir()) {
            throw new IOException("Could not create staging library");
        }
        Set<String> names = new HashSet<>();
        long total = 0;
        byte[] buffer = new byte[64 * 1024];
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (entry.isDirectory() || !isReadingPath(name)) {
                    continue;
                }
                if (!names.add(name) || names.size() > 200) {
                    throw new IOException("Invalid library entries");
                }
                File output = new File(staging, name);
                File parent = output.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Could not create library folder");
                }
                try (FileOutputStream file = new FileOutputStream(output)) {
                    byte[] header = new byte[5];
                    for (int index = 0; index < header.length; index++) {
                        int value = zip.read();
                        if (value < 0) {
                            throw new IOException("Truncated PDF");
                        }
                        header[index] = (byte) value;
                    }
                    if (header[0] != '%' || header[1] != 'P' || header[2] != 'D' || header[3] != 'F'
                            || header[4] != '-') {
                        throw new IOException("Library entry is not a PDF");
                    }
                    file.write(header);
                    total += header.length;
                    int count;
                    while ((count = zip.read(buffer)) != -1) {
                        total += count;
                        // Enforce the limit on extracted bytes. ZIP size metadata can be missing or inaccurate.
                        if (total > MAX_TOTAL_BYTES) {
                            throw new IOException("Library exceeds size limit");
                        }
                        file.write(buffer, 0, count);
                    }
                }
            }
            if (names.isEmpty()) {
                throw new IOException("The ZIP does not contain reading pack PDFs");
            }
            // Keep the active library until the entire replacement has passed validation.
            if (library.exists() && !library.renameTo(backup)) {
                throw new IOException("Could not preserve previous library");
            }
            if (!staging.renameTo(library)) {
                if (backup.exists()) {
                    backup.renameTo(library);
                }
                throw new IOException("Could not install library");
            }
            deleteTree(backup);
            return names.size();
        } finally {
            deleteTree(staging);
        }
    }

    private static void deleteTree(File entry) {
        File[] children = entry.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        }
        entry.delete();
    }
}
