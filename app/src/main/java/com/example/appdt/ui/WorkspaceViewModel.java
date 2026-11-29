package com.example.appdt.ui;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import com.example.appdt.R;
import com.example.appdt.model.DocumentModel;
import com.example.appdt.model.RecentActivityModel;
import com.example.appdt.model.ToolKind;
import com.example.appdt.repository.WorkspaceRepository;
import com.example.appdt.utils.DocumentPicker;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class WorkspaceViewModel extends ViewModel {
    private static final String SELECTED_TAB = "selected_tab";
    private static final long MAX_READ_BYTES = 100L * 1024 * 1024;
    private final SavedStateHandle state;
    private final WorkspaceRepository repository;
    private final ExecutorService documentExecutor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, Future<?>> documentJobs = new ConcurrentHashMap<>();
    private final MutableLiveData<ImportFeedback> importFeedback = new MutableLiveData<>();

    public static final class ImportFeedback {
        public final int messageRes;
        @Nullable public final String documentName;
        public final boolean shortDuration;

        ImportFeedback(int messageRes, @Nullable String documentName, boolean shortDuration) {
            this.messageRes = messageRes;
            this.documentName = documentName;
            this.shortDuration = shortDuration;
        }
    }

    public WorkspaceViewModel(SavedStateHandle state) {
        this.state = state;
        this.repository = WorkspaceRepository.getInstance();
        ContentResolver resolver = repository.getContentResolver();
        List<DocumentModel> saved = repository.getDocuments().getValue();
        if (resolver != null && saved != null) {
            for (DocumentModel document : saved) {
                if (!document.isReady() && !document.isFailed()) {
                    Future<?> job = documentExecutor.submit(() -> readDocument(document, resolver));
                    documentJobs.put(document.getId(), job);
                }
            }
        }
    }

    public LiveData<Integer> getSelectedTab() {
        return state.getLiveData(SELECTED_TAB, R.id.nav_home);
    }

    public void selectTab(int tabId) {
        if (tabId == R.id.nav_home || tabId == R.id.nav_files
                || tabId == R.id.nav_community || tabId == R.id.nav_account) {
            state.set(SELECTED_TAB, tabId);
        }
    }

    public LiveData<List<DocumentModel>> getDocuments() {
        return repository.getDocuments();
    }

    public LiveData<List<RecentActivityModel>> getRecentActivities() {
        return repository.getRecentActivities();
    }

    public WorkspaceRepository.AddResult addDocument(DocumentModel document,
                                                    ContentResolver resolver) {
        WorkspaceRepository.AddResult result = repository.addDocument(document);
        if (result == WorkspaceRepository.AddResult.ADDED) {
            Future<?> job = documentExecutor.submit(() -> readDocument(document, resolver));
            documentJobs.put(document.getId(), job);
        }
        return result;
    }

    public boolean hasReadyDocumentFor(ToolKind tool) {
        return repository.hasReadyDocumentFor(tool);
    }

    public LiveData<ImportFeedback> getImportFeedback() {
        return importFeedback;
    }

    public void clearImportFeedback() {
        importFeedback.setValue(null);
    }

    public void importDocuments(List<Uri> uris, ContentResolver resolver, String unnamedDocument) {
        if (uris == null || uris.isEmpty() || cleared || documentExecutor.isShutdown()) return;
        documentExecutor.execute(() -> {
            List<DocumentModel> metadataBatch = new ArrayList<>();
            boolean hasInvalidUri = false;
            for (Uri uri : uris) {
                if (cleared || Thread.currentThread().isInterrupted()) return;
                if (!DocumentPicker.isAllowedPickedUri(uri)) {
                    hasInvalidUri = true;
                    continue;
                }
                metadataBatch.add(DocumentPicker.readMetadata(resolver, uri, unnamedDocument));
            }
            if (cleared || Thread.currentThread().isInterrupted()) return;
            final boolean invalidUriSeen = hasInvalidUri;
            mainHandler.post(() -> {
                if (cleared || documentExecutor.isShutdown()) return;
                ImportFeedback finalFeedback = invalidUriSeen
                        ? new ImportFeedback(R.string.unsupported_document, null, false) : null;
                for (DocumentModel document : metadataBatch) {
                    if (!DocumentPicker.isSupported(document)) {
                        finalFeedback = new ImportFeedback(R.string.unsupported_document, null, false);
                        continue;
                    }
                    WorkspaceRepository.AddResult result = addDocument(document, resolver);
                    if (result == WorkspaceRepository.AddResult.ADDED) {
                        DocumentPicker.keepReadPermission(resolver, Uri.parse(document.getPath()));
                        finalFeedback = new ImportFeedback(
                                R.string.document_added, document.getName(), true);
                    } else {
                        finalFeedback = new ImportFeedback(
                                result == WorkspaceRepository.AddResult.DUPLICATE
                                        ? R.string.duplicate_document : R.string.workspace_full,
                                null, false);
                    }
                }
                if (finalFeedback != null) importFeedback.setValue(finalFeedback);
            });
        });
    }

    public void removeDocument(String id) {
        Future<?> job = documentJobs.remove(id);
        if (job != null) job.cancel(true);
        repository.removeDocument(id);
    }

    private void readDocument(DocumentModel document, ContentResolver resolver) {
        String id = document.getId();
        Uri uri = Uri.parse(document.getPath());
        if (!DocumentPicker.isReadableUri(repository.getAppContext(), uri)) {
            postIfActive(() -> repository.markFailed(id));
            return;
        }
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) throw new IOException("Document provider returned no stream");
            byte[] buffer = new byte[64 * 1024];
            long read = 0L;
            int lastProgress = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (cleared || Thread.currentThread().isInterrupted()) return;
                read += count;
                if (read > MAX_READ_BYTES) {
                    throw new IOException("Document stream exceeds maximum size");
                }
                if (document.getSize() > 0L) {
                    int progress = Math.min(90,
                            (int) Math.round((double) read * 90 / document.getSize()));
                    if (progress >= lastProgress + 10 || (progress >= 90 && lastProgress < 90)) {
                        lastProgress = progress;
                        postProgress(id, progress);
                    }
                }
            }
            if (cleared || Thread.currentThread().isInterrupted()) return;
            if (lastProgress < 90) postProgress(id, 90);
            if (!cleared && !Thread.currentThread().isInterrupted()) postProgress(id, 100);
        } catch (IOException | SecurityException error) {
            postIfActive(() -> repository.markFailed(id));
        } finally {
            documentJobs.remove(id);
        }
    }

    private void postProgress(String id, int progress) {
        postIfActive(() -> repository.updateProgress(id, progress));
    }

    private void postIfActive(Runnable action) {
        if (!cleared) {
            mainHandler.post(() -> {
                if (!cleared) action.run();
            });
        }
    }

    private volatile boolean cleared;

    @Override
    protected void onCleared() {
        cleared = true;
        for (Future<?> job : documentJobs.values()) {
            job.cancel(true);
        }
        documentJobs.clear();
        documentExecutor.shutdownNow();
        mainHandler.removeCallbacksAndMessages(null);
        super.onCleared();
    }
}
