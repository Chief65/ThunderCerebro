package com.thundermc.remote;

import android.app.Activity;
import android.content.DialogInterface;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;

public class BiometricHelper {

    public interface Callback {
        void onBiometricSuccess();
        void onBiometricError(String message);
    }

    public static void authenticate(Activity act, final Callback cb) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        try {
            BiometricPrompt prompt = new BiometricPrompt.Builder(act)
                    .setTitle("ThunderRemote")
                    .setSubtitle("Verifica tu huella para acceder")
                    .setNegativeButton("Usar contrasena", act.getMainExecutor(), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {}
                    })
                    .build();
            prompt.authenticate(new CancellationSignal(), act.getMainExecutor(), new BioCallback(cb));
        } catch (Exception e) {
            if (cb != null) cb.onBiometricError("Biometria no disponible: " + e.getMessage());
        }
    }

    private static class BioCallback extends BiometricPrompt.AuthenticationCallback {
        private final Callback cb;
        BioCallback(Callback cb) { this.cb = cb; }

        @Override
        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
            if (cb != null) cb.onBiometricSuccess();
        }

        @Override
        public void onAuthenticationError(int errorCode, CharSequence errString) {
            if (cb == null) return;
            // Ignore normal user cancel / negative button
            if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                    || errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    || errorCode == 13) {
                return;
            }
            cb.onBiometricError(errString != null ? errString.toString() : "Error de biometria");
        }
    }
}
