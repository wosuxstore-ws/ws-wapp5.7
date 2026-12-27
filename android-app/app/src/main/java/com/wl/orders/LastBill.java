package com.wl.orders;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The last sale's receipt: kept on the phone, shown again and shared to WhatsApp or any other app. */
final class LastBill {
    private static File file(Context c) {
        return new File(c.getFilesDir(), "last_bill.png");
    }

    private static final String PREFS = "last_bill", PHONE = "phone";

    /** Keeps the picture exactly as printed (same date and time), replacing the previous bill. */
    static void save(Context c, Bitmap image, String phone) {
        c.getSharedPreferences(PREFS, 0).edit().putString(PHONE, phone).apply();
        try (FileOutputStream out = new FileOutputStream(file(c))) {
            image.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            Toast.makeText(c, "Couldn't keep this bill for later", Toast.LENGTH_LONG).show();
        }
    }

    /** Reports > "Last Bill". */
    static void open(Context c) {
        Bitmap image = BitmapFactory.decodeFile(file(c).getAbsolutePath());
        if (image == null) {
            Toast.makeText(c, "No bill yet. It appears here after your next sale.", Toast.LENGTH_LONG).show();
            return;
        }
        show(c, image, c.getSharedPreferences(PREFS, 0).getString(PHONE, ""), null);
    }

    /** The receipt with its share buttons. onClose may be null. */
    static void show(Context c, Bitmap image, String phone, Runnable onClose) {
        ImageView view = new ImageView(c);
        view.setImageBitmap(image);
        view.setAdjustViewBounds(true);
        ScrollView scroll = new ScrollView(c);
        scroll.addView(view);
        Button whatsApp = new Button(c);
        whatsApp.setText("Send to customer on WhatsApp");
        whatsApp.setOnClickListener(v -> askNumber(c, image, phone));
        LinearLayout content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(whatsApp);
        content.addView(scroll);
        AlertDialog dialog = new AlertDialog.Builder(c)
                .setView(content)
                .setPositiveButton("Share PNG", null)
                .setNeutralButton("Share PDF", null)
                .setNegativeButton("Done", null)
                .setCancelable(false)
                .create();
        if (onClose != null) dialog.setOnDismissListener(d -> onClose.run());
        dialog.show();
        // set after show() so sharing doesn't close the bill
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> share(c, image, false));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> share(c, image, true));
    }

    /** Shows the number given at the sale, so it can be checked or typed in before sending. */
    private static void askNumber(Context c, Bitmap image, String phone) {
        EditText input = new EditText(c);
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setHint("03001234567");
        input.setText(phone);
        AlertDialog dialog = new AlertDialog.Builder(c)
                .setTitle("Customer's WhatsApp number")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Next", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String number = international(input.getText().toString());
            if (number == null) {
                input.setError("Enter the full number");
                return;
            }
            dialog.dismiss();
            pickWhatsApp(c, image, number);
        });
    }

    /** 0300 1234567 -> 923001234567 (WhatsApp wants the country code, no + or spaces). null = not a number. */
    static String international(String typed) {
        String s = typed.trim();
        String digits = s.replaceAll("[^0-9]", "");
        if (!s.startsWith("+")) {
            if (digits.startsWith("00")) digits = digits.substring(2);
            else if (digits.length() == 11 && digits.startsWith("03")) digits = "92" + digits.substring(1);
            else if (digits.length() == 10 && digits.startsWith("3")) digits = "92" + digits;
        }
        return digits.length() < 10 || digits.length() > 15 || digits.startsWith("0") ? null : digits;
    }

    /** Asks only when the phone has both WhatsApp and WhatsApp Business. */
    private static void pickWhatsApp(Context c, Bitmap image, String number) {
        String[] packages = {"com.whatsapp", "com.whatsapp.w4b"};
        String[] names = {"WhatsApp", "WhatsApp Business"};
        List<String> found = new ArrayList<>();
        List<CharSequence> labels = new ArrayList<>();
        for (int i = 0; i < packages.length; i++) {
            try {
                c.getPackageManager().getPackageInfo(packages[i], 0);
                found.add(packages[i]);
                labels.add(names[i]);
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        if (found.isEmpty()) {
            Toast.makeText(c, "WhatsApp is not installed on this phone", Toast.LENGTH_LONG).show();
        } else if (found.size() == 1) {
            sendWhatsApp(c, image, number, found.get(0));
        } else {
            new AlertDialog.Builder(c)
                    .setTitle("Send from")
                    .setItems(labels.toArray(new CharSequence[0]),
                            (d, which) -> sendWhatsApp(c, image, number, found.get(which)))
                    .show();
        }
    }

    /** Opens that customer's chat in this phone's WhatsApp with the bill attached; Send is tapped there. */
    private static void sendWhatsApp(Context c, Bitmap image, String number, String app) {
        Intent send = intentFor(c, image, false);
        if (send == null) return;
        send.setPackage(app).putExtra("jid", number + "@s.whatsapp.net");
        try {
            c.startActivity(send);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(c, "Couldn't open WhatsApp", Toast.LENGTH_LONG).show();
        }
    }

    private static void share(Context c, Bitmap image, boolean pdf) {
        Intent send = intentFor(c, image, pdf);
        if (send != null) c.startActivity(Intent.createChooser(send, "Share bill"));
    }

    /** Writes the bill to a file and builds the "send this file" request; null if it couldn't. */
    private static Intent intentFor(Context c, Bitmap image, boolean pdf) {
        File dir = new File(c.getCacheDir(), "bill_photos");
        dir.mkdirs();
        File file = new File(dir, "wosux-bill-" + System.currentTimeMillis() + (pdf ? ".pdf" : ".png"));
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (pdf) {
                PdfDocument doc = new PdfDocument();
                PdfDocument.Page page = doc.startPage(
                        new PdfDocument.PageInfo.Builder(image.getWidth(), image.getHeight(), 1).create());
                page.getCanvas().drawBitmap(image, 0, 0, null);
                doc.finishPage(page);
                doc.writeTo(out);
                doc.close();
            } else {
                image.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        } catch (IOException e) {
            Toast.makeText(c, "Couldn't create the file", Toast.LENGTH_LONG).show();
            return null;
        }
        Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".fileprovider", file);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(pdf ? "application/pdf" : "image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("bill", uri));
        return send;
    }
}
