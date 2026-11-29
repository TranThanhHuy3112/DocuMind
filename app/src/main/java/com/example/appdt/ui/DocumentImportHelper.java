package com.example.appdt.ui;

import android.net.Uri;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.appdt.R;
import com.example.appdt.model.DocumentModel;
import com.example.appdt.repository.WorkspaceRepository;
import com.example.appdt.utils.DocumentPicker;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

/** Shares document picker launch and import-feedback rendering between Home and Files tabs. */
final class DocumentImportHelper {
    private final Fragment fragment;
    private final ActivityResultLauncher<String[]> picker;
    private WorkspaceViewModel viewModel;

    DocumentImportHelper(Fragment fragment) {
        this.fragment = fragment;
        this.picker = fragment.registerForActivityResult(
                new ActivityResultContracts.OpenMultipleDocuments(), this::onDocumentsSelected);
    }

    void bind(WorkspaceViewModel viewModel) {
        this.viewModel = viewModel;
    }

    void openPicker() {
        if (viewModel == null) return;
        List<DocumentModel> current = viewModel.getDocuments().getValue();
        if (current != null && current.size() >= WorkspaceRepository.MAX_DOCUMENTS) {
            showMessage(R.string.workspace_full);
            return;
        }
        picker.launch(DocumentPicker.mimeTypes());
    }

    void showImportFeedback(@Nullable WorkspaceViewModel.ImportFeedback feedback) {
        View root = fragment.getView();
        if (feedback == null || root == null || viewModel == null) return;
        String text = feedback.documentName != null
                ? fragment.getString(feedback.messageRes, feedback.documentName)
                : fragment.getString(feedback.messageRes);
        Snackbar.make(root, text,
                feedback.shortDuration ? Snackbar.LENGTH_SHORT : Snackbar.LENGTH_LONG).show();
        viewModel.clearImportFeedback();
    }

    void showMessage(int messageRes) {
        View root = fragment.getView();
        if (root != null) {
            Snackbar.make(root, messageRes, Snackbar.LENGTH_LONG).show();
        }
    }

    private void onDocumentsSelected(List<Uri> uris) {
        if (uris == null || uris.isEmpty() || !fragment.isAdded() || viewModel == null) return;
        viewModel.importDocuments(uris,
                fragment.requireContext().getApplicationContext().getContentResolver(),
                fragment.getString(R.string.unnamed_document));
    }
}
