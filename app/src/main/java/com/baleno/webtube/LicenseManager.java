package com.baleno.webtube;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.widget.EditText;
import android.widget.Toast;
import java.security.MessageDigest;

public class LicenseManager {
    // Apna secret code yahan change kar sakte ho (Key Generator mein bhi same rakhna)
    private static final String SECRET = "CARCAST_PRO_2027_SECRET";
    private static final String PREF = "carcast_license";

    public static String getDeviceCode(Context ctx) {
        String id = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
        if (id == null) id = "UNKNOWN";
        String hash = sha256(id).substring(0, 8).toUpperCase();
        return hash.substring(0, 4) + "-" + hash.substring(4, 8);
    }

    public static String expectedKey(String deviceCode) {
        String hash = sha256(deviceCode.trim().toUpperCase() + ":" + SECRET).substring(0, 8).toUpperCase();
        return hash.substring(0, 4) + "-" + hash.substring(4, 8);
    }

    public static boolean isActivated(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String saved = sp.getString("key", "");
        return saved.equalsIgnoreCase(expectedKey(getDeviceCode(ctx)));
    }

    public static void checkOrPrompt(Activity act) {
        if (isActivated(act)) return;
        String devCode = getDeviceCode(act);
        EditText input = new EditText(act);
        input.setHint("XXXX-XXXX");

        new AlertDialog.Builder(act)
            .setTitle("CarCast Pro Activation")
            .setMessage("Your Device Code: " + devCode + "\n\nPayment ke baad yeh code WhatsApp par bhejein aur License Key enter karein:")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("Activate", (d, w) -> {
                String entered = input.getText().toString().trim().toUpperCase();
                if (entered.equals(expectedKey(devCode))) {
                    act.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("key", entered).apply();
                    Toast.makeText(act, "CarCast Activated!", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(act, "Invalid Key! Dobara try karo.", Toast.LENGTH_SHORT).show();
                    checkOrPrompt(act);
                }
            })
            .setNegativeButton("Exit", (d, w) -> act.finish())
            .show();
    }

    private static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] b = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) { return "00000000"; }
    }
}
