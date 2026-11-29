package com.example.appdt.ui.auth;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.appdt.R;
import com.example.appdt.databinding.ActivityRegisterBinding;
import com.example.appdt.model.AuthResult;
import com.example.appdt.model.OtpChallenge;
import com.example.appdt.repository.AuthRepository;
import com.google.android.material.textfield.TextInputLayout;

public final class RegisterActivity extends BaseAuthActivity {
    private static final String NAVIGATED = "navigated_to_verify";
    private static final java.util.regex.Pattern HAS_UPPER = java.util.regex.Pattern.compile("[A-Z]");
    private static final java.util.regex.Pattern HAS_LOWER = java.util.regex.Pattern.compile("[a-z]");
    private static final java.util.regex.Pattern HAS_DIGIT = java.util.regex.Pattern.compile("[0-9]");
    private static final int[] SCORE_COLORS = {
            R.color.pwm_weak, R.color.pwm_fair, R.color.pwm_strong, R.color.pwm_very_strong
    };
    private static final int[] SCORE_LABELS = {
            R.string.auth_strength_weak, R.string.auth_strength_fair,
            R.string.auth_strength_good, R.string.auth_strength_strong
    };
    private ActivityRegisterBinding binding;
    private AuthViewModel viewModel;
    private boolean navigated;

    @Override protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        navigated = savedInstanceState != null && savedInstanceState.getBoolean(NAVIGATED);
        viewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        binding.registerContinue.setOnClickListener(ignored -> submit());
        binding.registerLoginLink.setOnClickListener(ignored -> {
            Intent intent = new Intent(this, LoginActivity.class);
            startActivity(intent);
            finish();
        });
        installLiveValidation();
        viewModel.getRegisterState().observe(this, this::renderResult);
    }

    private void installLiveValidation() {
        watch(binding.registerName, () -> binding.registerNameLayout.setError(null));
        watch(binding.registerEmail, () -> binding.registerEmailLayout.setError(null));
        watch(binding.registerPassword, () -> {
            binding.registerPasswordLayout.setError(null);
            updatePasswordStrength();
            updateConfirmationError();
        });
        watch(binding.registerConfirmation, this::updateConfirmationError);
    }

    private void updatePasswordStrength() {
        String password = value(binding.registerPassword);
        View[] bars = {binding.pwmBar1, binding.pwmBar2, binding.pwmBar3, binding.pwmBar4};
        if (password.isEmpty()) {
            int muted = getColor(R.color.workspace_outline);
            for (View bar : bars) {
                ViewCompat.setBackgroundTintList(bar, ColorStateList.valueOf(muted));
            }
            binding.pwmLabel.setText(R.string.auth_password_hint);
            binding.pwmLabel.setTextColor(getColor(R.color.workspace_muted));
            return;
        }
        int score = 0;
        if (password.length() >= 8) score++;
        if (HAS_UPPER.matcher(password).find()) score++;
        if (HAS_LOWER.matcher(password).find()) score++;
        if (HAS_DIGIT.matcher(password).find()) score++;
        if (score == 0) score = 1;

        int activeColor = getColor(SCORE_COLORS[score - 1]);
        int inactiveColor = getColor(R.color.workspace_outline);
        for (int i = 0; i < bars.length; i++) {
            int color = i < score ? activeColor : inactiveColor;
            ViewCompat.setBackgroundTintList(bars[i], ColorStateList.valueOf(color));
        }
        binding.pwmLabel.setText(SCORE_LABELS[score - 1]);
        binding.pwmLabel.setTextColor(activeColor);
    }

    private void updateConfirmationError() {
        String confirmation = value(binding.registerConfirmation);
        binding.registerConfirmationLayout.setError(!confirmation.isEmpty()
                && !confirmation.equals(value(binding.registerPassword))
                ? getString(R.string.auth_error_confirm) : null);
    }

    private void submit() {
        String name = value(binding.registerName).trim();
        String email = value(binding.registerEmail).trim();
        String password = value(binding.registerPassword);
        String confirmation = value(binding.registerConfirmation);
        binding.registerMessage.setVisibility(View.GONE);
        binding.registerNameLayout.setError(null);
        binding.registerEmailLayout.setError(null);
        binding.registerPasswordLayout.setError(null);
        binding.registerConfirmationLayout.setError(null);

        TextInputLayout firstError = null;
        if (name.isEmpty()) {
            binding.registerNameLayout.setError(getString(R.string.auth_error_name));
            firstError = binding.registerNameLayout;
        } else if (name.length() > 80) {
            binding.registerNameLayout.setError(getString(R.string.account_name_invalid));
            firstError = binding.registerNameLayout;
        }
        if (!AuthRepository.isValidEmail(email)) {
            binding.registerEmailLayout.setError(getString(R.string.auth_error_email));
            if (firstError == null) firstError = binding.registerEmailLayout;
        }
        if (!AuthRepository.isStrongPassword(password)) {
            binding.registerPasswordLayout.setError(getString(R.string.auth_error_password));
            if (firstError == null) firstError = binding.registerPasswordLayout;
        }
        if (!password.equals(confirmation)) {
            binding.registerConfirmationLayout.setError(getString(R.string.auth_error_confirm));
            if (firstError == null) firstError = binding.registerConfirmationLayout;
        }
        if (firstError != null) {
            if (firstError.getEditText() != null) firstError.getEditText().requestFocus();
            return;
        }
        viewModel.register(name, email, password, confirmation);
    }

    private void renderResult(AuthResult<OtpChallenge> result) {
        boolean loading = result.getStatus() == AuthResult.Status.LOADING;
        binding.registerProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.registerContinue.setEnabled(!loading);
        binding.registerLoginLink.setEnabled(!loading);
        if (result.getStatus() == AuthResult.Status.ERROR) {
            renderError(result.getError());
        } else if (result.getStatus() == AuthResult.Status.SUCCESS && !navigated) {
            navigated = true;
            Intent intent = new Intent(this, VerifyOtpActivity.class);
            intent.putExtra(VerifyOtpActivity.EXTRA_EMAIL, result.getValue().getEmail());
            intent.putExtra(VerifyOtpActivity.EXTRA_SEND_FAILED,
                    result.getValue().getExpiresAt() == 0L);
            startActivity(intent);
            finish();
        }
    }

    private void renderError(AuthResult.Error error) {
        switch (error) {
            case NAME_REQUIRED:
                binding.registerNameLayout.setError(getString(R.string.auth_error_name));
                break;
            case INVALID_EMAIL:
                binding.registerEmailLayout.setError(getString(R.string.auth_error_email));
                break;
            case WEAK_PASSWORD:
                binding.registerPasswordLayout.setError(getString(R.string.auth_error_password));
                break;
            case PASSWORD_MISMATCH:
                binding.registerConfirmationLayout.setError(getString(R.string.auth_error_confirm));
                break;
            case EMAIL_EXISTS:
                binding.registerEmailLayout.setError(getString(R.string.auth_error_email_exists));
                break;
            default:
                showMessage(binding.registerMessage, error == AuthResult.Error.OTP_LOCKED
                        ? R.string.auth_error_otp_locked : R.string.auth_error_storage);
                break;
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean(NAVIGATED, navigated);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        binding = null;
        super.onDestroy();
    }
}
