package com.storagetinder.media;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Shared Java utility for scanning image/video files, inspecting metadata,
 * formatting file sizes, and permanently deleting left-swiped media files
 * across JVM targets (Android and Desktop).
 */
public final class MediaFileMetadataHelper {

    public static final String KIND_IMAGE = "IMAGE";
    public static final String KIND_VIDEO = "VIDEO";

    private static final Set<String> IMAGE_EXTENSIONS = Set.of(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif"
    );

    private static final Set<String> VIDEO_EXTENSIONS = Set.of(
            "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v"
    );

    private static final Set<String> IGNORED_DIR_NAMES = Set.of(
            ".git", ".gradle", ".idea", "node_modules", "$recycle.bin",
            "system volume information", "android"
    );

    private MediaFileMetadataHelper() {
    }

    public static final class ScannedMediaRecord {
        private final String path;
        private final String fileName;
        private final String parentFolderName;
        private final long sizeBytes;
        private final long lastModifiedEpochMs;
        private final String kind;

        public ScannedMediaRecord(
                String path,
                String fileName,
                String parentFolderName,
                long sizeBytes,
                long lastModifiedEpochMs,
                String kind
        ) {
            this.path = path;
            this.fileName = fileName;
            this.parentFolderName = parentFolderName;
            this.sizeBytes = sizeBytes;
            this.lastModifiedEpochMs = lastModifiedEpochMs;
            this.kind = kind;
        }

        public String getPath() {
            return path;
        }

        public String getFileName() {
            return fileName;
        }

        public String getParentFolderName() {
            return parentFolderName;
        }

        public long getSizeBytes() {
            return sizeBytes;
        }

        public long getLastModifiedEpochMs() {
            return lastModifiedEpochMs;
        }

        public String getKind() {
            return kind;
        }
    }

    public static final class DeleteBatchReport {
        private final int deletedCount;
        private final int failedCount;
        private final long freedBytes;
        private final List<String> failedPaths;

        public DeleteBatchReport(int deletedCount, int failedCount, long freedBytes, List<String> failedPaths) {
            this.deletedCount = deletedCount;
            this.failedCount = failedCount;
            this.freedBytes = freedBytes;
            this.failedPaths = Collections.unmodifiableList(new ArrayList<>(failedPaths));
        }

        public int getDeletedCount() {
            return deletedCount;
        }

        public int getFailedCount() {
            return failedCount;
        }

        public long getFreedBytes() {
            return freedBytes;
        }

        public List<String> getFailedPaths() {
            return failedPaths;
        }
    }

    public static String extractExtension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    public static boolean isSupportedMediaFile(Path path) {
        if (path == null || path.getFileName() == null) {
            return false;
        }
        String ext = extractExtension(path.getFileName().toString());
        return IMAGE_EXTENSIONS.contains(ext) || VIDEO_EXTENSIONS.contains(ext);
    }

    public static String detectMediaKind(Path path) {
        if (path == null || path.getFileName() == null) {
            return KIND_IMAGE;
        }
        String ext = extractExtension(path.getFileName().toString());
        return VIDEO_EXTENSIONS.contains(ext) ? KIND_VIDEO : KIND_IMAGE;
    }

    public static List<ScannedMediaRecord> scanDirectories(List<Path> roots, boolean recursive) {
        if (roots == null || roots.isEmpty()) {
            return Collections.emptyList();
        }
        List<ScannedMediaRecord> results = new ArrayList<>();
        for (Path root : roots) {
            if (root == null || !Files.exists(root) || !Files.isDirectory(root)) {
                continue;
            }
            int maxDepth = recursive ? Integer.MAX_VALUE : 1;
            try {
                Files.walkFileTree(root, Collections.emptySet(), maxDepth, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                        if (!dir.equals(root)) {
                            Path namePath = dir.getFileName();
                            if (namePath != null) {
                                String dirName = namePath.toString().toLowerCase(Locale.ROOT);
                                if (dirName.startsWith(".") || IGNORED_DIR_NAMES.contains(dirName)) {
                                    return FileVisitResult.SKIP_SUBTREE;
                                }
                            }
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (attrs.isRegularFile() && isSupportedMediaFile(file)) {
                            String fileName = file.getFileName().toString();
                            Path parent = file.getParent();
                            String parentName = (parent != null && parent.getFileName() != null)
                                    ? parent.getFileName().toString()
                                    : "Root";
                            results.add(new ScannedMediaRecord(
                                    file.toAbsolutePath().normalize().toString(),
                                    fileName,
                                    parentName,
                                    attrs.size(),
                                    attrs.lastModifiedTime().toMillis(),
                                    detectMediaKind(file)
                            ));
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException exc) {
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException ignored) {
                // Skip inaccessible root directories safely.
            }
        }
        return results;
    }

    public static DeleteBatchReport permanentlyDeleteFiles(List<Path> paths) {
        if (paths == null || paths.isEmpty()) {
            return new DeleteBatchReport(0, 0, 0L, Collections.emptyList());
        }
        int deleted = 0;
        int failed = 0;
        long freed = 0L;
        List<String> failedPaths = new ArrayList<>();

        for (Path path : paths) {
            if (path == null) {
                continue;
            }
            try {
                long size = Files.exists(path) ? Files.size(path) : 0L;
                boolean removed = Files.deleteIfExists(path);
                if (removed) {
                    deleted++;
                    freed += size;
                } else {
                    failed++;
                    failedPaths.add(path.toString());
                }
            } catch (Exception ex) {
                failed++;
                failedPaths.add(path.toString());
            }
        }
        return new DeleteBatchReport(deleted, failed, freed, failedPaths);
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format(Locale.US, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(Locale.US, "%.1f MB", mb);
        }
        double gb = mb / 1024.0;
        return String.format(Locale.US, "%.2f GB", gb);
    }
}
