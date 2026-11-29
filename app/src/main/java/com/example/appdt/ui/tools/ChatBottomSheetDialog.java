package com.example.appdt.ui.tools;

import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.appdt.R;
import com.example.appdt.model.DocumentModel;
import com.example.appdt.model.ToolKind;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;
import java.util.Collections;

public final class ChatBottomSheetDialog extends ToolSheet {
    @Override protected ToolKind tool() { return ToolKind.CHAT; }
    @Override protected int title() { return R.string.chat_title; }
    @Override protected int subtitle() { return R.string.chat_subtitle; }

    @Override protected void render(List<DocumentModel> sources) {
        DocumentModel source = selectedSource(sources);
        addText(binding.toolContent, getString(R.string.tool_source, source.getName()), 13, true);
        addText(binding.toolContent, getString(R.string.ai_send_notice), 13, false);
        LinearLayout messages = new LinearLayout(requireContext());
        messages.setId(R.id.chat_messages);
        messages.setOrientation(LinearLayout.VERTICAL);
        binding.toolContent.addView(messages);
        TextView guidance = addText(messages, getString(R.string.chat_start_hint), 14, false);
        TextInputLayout inputLayout = new TextInputLayout(requireContext());
        inputLayout.setHint(getString(R.string.chat_question_hint));
        TextInputEditText question = new TextInputEditText(inputLayout.getContext());
        question.setId(R.id.chat_question);
        question.setSingleLine(false);
        question.setMaxLines(3);
        question.setImeOptions(EditorInfo.IME_ACTION_SEND);
        inputLayout.addView(question);
        binding.toolActions.addView(inputLayout);
        LinearLayout suggestions = new LinearLayout(requireContext());
        suggestions.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton summary = new MaterialButton(requireContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        summary.setText(R.string.chat_suggest_summary);
        MaterialButton numbers = new MaterialButton(requireContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        numbers.setText(R.string.chat_suggest_numbers);
        LinearLayout.LayoutParams suggestionLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        suggestionLp.setMarginEnd(dp(4));
        LinearLayout.LayoutParams secondLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        secondLp.setMarginStart(dp(4));
        suggestions.setPadding(0, dp(8), 0, dp(4));
        suggestions.addView(summary, suggestionLp);
        suggestions.addView(numbers, secondLp);
        binding.toolContent.addView(suggestions);
        summary.setOnClickListener(view -> question.setText(R.string.chat_suggest_summary_question));
        numbers.setOnClickListener(view -> question.setText(R.string.chat_suggest_numbers_question));
        MaterialButton send = addActionButton(R.string.chat_send);
        send.setId(R.id.chat_send);
        send.setOnClickListener(view -> {
            String message = question.getText() == null ? "" : question.getText().toString().trim();
            if (message.isEmpty()) {
                inputLayout.setError(getString(R.string.chat_question_required));
                return;
            }
            inputLayout.setError(null);
            messages.removeView(guidance);
            TextView user = addBubble(messages, message, true);
            user.setContentDescription(getString(R.string.chat_your_question, message));
            TextView answer = addBubble(messages, "", false);
            askAi(Collections.singletonList(source), "Trả lời câu hỏi sau dựa trên tài liệu: "
                    + message, answer, send);
            question.setText("");
            binding.toolScroll.post(() -> {
                if (binding != null) binding.toolScroll.fullScroll(android.view.View.FOCUS_DOWN);
            });
        });
    }

    private TextView addBubble(LinearLayout parent, String content, boolean isUser) {
        TextView bubble = new TextView(requireContext());
        bubble.setText(content);
        bubble.setTextSize(isUser ? 14.5f : 14f);
        bubble.setBackgroundResource(isUser ? R.drawable.bg_bubble_user : R.drawable.bg_bubble_ai);
        bubble.setTextColor(requireContext().getColor(
                isUser ? R.color.on_accent : R.color.workspace_text));
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = isUser ? Gravity.END : Gravity.START;
        params.topMargin = dp(6);
        params.bottomMargin = dp(2);
        if (isUser) {
            params.setMarginStart(dp(36));
        } else {
            params.setMarginEnd(dp(36));
        }
        parent.addView(bubble, params);
        return bubble;
    }
}
