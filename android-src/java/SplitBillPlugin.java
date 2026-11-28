package io.github.iiddon.splitbill;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.util.Base64;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bagian Android dari Split Bill:
 * - getWhatsAppContacts: nama + nomor kontak yang punya WhatsApp (dibaca di HP, tidak dikirim ke mana pun)
 * - shareWhatsApp: kirim gambar/teks langsung ke WhatsApp tanpa daftar aplikasi; dengan nomor, langsung ke chat orang itu
 * - saveFile: simpan gambar ke Galeri atau file ke folder Download
 */
@CapacitorPlugin(
    name = "SplitBill",
    permissions = { @Permission(alias = "contacts", strings = { Manifest.permission.READ_CONTACTS }) }
)
public class SplitBillPlugin extends Plugin {

    private static final String WA = "com.whatsapp";
    private static final String WA_BIZ = "com.whatsapp.w4b";

    private boolean installed(String pkg) {
        try {
            getContext().getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @PluginMethod
    public void appInfo(PluginCall call) {
        JSObject r = new JSObject();
        try {
            PackageInfo pi = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            r.put("versionName", pi.versionName);
            long code = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            r.put("versionCode", code);
        } catch (Exception ignored) {
        }
        r.put("whatsapp", installed(WA));
        r.put("whatsappBusiness", installed(WA_BIZ));
        call.resolve(r);
    }

    @PluginMethod
    public void getWhatsAppContacts(final PluginCall call) {
        if (getPermissionState("contacts") != PermissionState.GRANTED) {
            call.reject("Izin kontak belum diberikan", "NO_PERMISSION");
            return;
        }
        new Thread(() -> {
            try {
                ContentResolver cr = getContext().getContentResolver();
                Map<String, JSObject> out = new LinkedHashMap<>();
                String[] proj = { ContactsContract.Data.DISPLAY_NAME, ContactsContract.Data.DATA1 };
                String sel = ContactsContract.Data.MIMETYPE + " IN (?,?)";
                String[] args = {
                    "vnd.android.cursor.item/vnd.com.whatsapp.profile",
                    "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile"
                };
                Cursor c = cr.query(ContactsContract.Data.CONTENT_URI, proj, sel, args, ContactsContract.Data.DISPLAY_NAME + " ASC");
                if (c != null) {
                    try {
                        while (c.moveToNext()) {
                            String name = c.getString(0);
                            String jid = c.getString(1);
                            if (jid == null) continue;
                            String num = jid.split("@")[0].replaceAll("[^0-9]", "");
                            if (num.length() < 8 || out.containsKey(num)) continue;
                            JSObject o = new JSObject();
                            o.put("name", name == null ? "" : name);
                            o.put("phone", num);
                            o.put("wa", true);
                            out.put(num, o);
                        }
                    } finally {
                        c.close();
                    }
                }
                String source = "whatsapp";
                if (out.isEmpty()) {
                    // WhatsApp tidak menyimpan tanda di kontak HP ini: pakai semua kontak yang punya nomor
                    source = "phone";
                    String[] p2 = {
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    };
                    Cursor k = cr.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, p2, null, null,
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
                    if (k != null) {
                        try {
                            while (k.moveToNext()) {
                                String name = k.getString(0);
                                String raw = k.getString(1);
                                if (raw == null) continue;
                                String key = raw.replaceAll("[^0-9]", "");
                                if (key.length() < 8 || out.containsKey(key)) continue;
                                JSObject o = new JSObject();
                                o.put("name", name == null ? "" : name);
                                o.put("phone", raw);
                                o.put("wa", false);
                                out.put(key, o);
                            }
                        } finally {
                            k.close();
                        }
                    }
                }
                JSArray arr = new JSArray();
                for (JSObject o : out.values()) arr.put(o);
                JSObject r = new JSObject();
                r.put("contacts", arr);
                r.put("source", source);
                call.resolve(r);
            } catch (Exception e) {
                call.reject(e.getMessage() == null ? "Kontak tidak bisa dibaca" : e.getMessage());
            }
        }).start();
    }

    private File writeCache(String b64, String filename) throws Exception {
        File dir = new File(getContext().getCacheDir(), "share");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, filename.replaceAll("[^a-zA-Z0-9._-]", "-"));
        FileOutputStream fo = new FileOutputStream(f);
        try {
            fo.write(Base64.decode(b64, Base64.DEFAULT));
        } finally {
            fo.close();
        }
        return f;
    }

    @PluginMethod
    public void readClipboard(final PluginCall call) {
        getActivity().runOnUiThread(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                String t = "";
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(getContext());
                    if (cs != null) t = cs.toString();
                }
                JSObject r = new JSObject();
                r.put("text", t);
                call.resolve(r);
            } catch (Exception e) {
                call.reject(e.getMessage() == null ? "Clipboard tidak bisa dibaca" : e.getMessage());
            }
        });
    }

    @PluginMethod
    public void copyImage(final PluginCall call) {
        final String b64 = call.getString("base64", "");
        final String filename = call.getString("filename", "tagihan.png");
        getActivity().runOnUiThread(() -> {
            try {
                File f = writeCache(b64, "salin-" + filename);
                Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
                ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm == null) throw new Exception("Clipboard tidak tersedia");
                cm.setPrimaryClip(ClipData.newUri(getContext().getContentResolver(), "Tagihan Split Bill", uri));
                call.resolve();
            } catch (Exception e) {
                call.reject(e.getMessage() == null ? "Gambar tidak bisa disalin" : e.getMessage());
            }
        });
    }

    @PluginMethod
    public void setTextZoom(final PluginCall call) {
        final int pct = call.getInt("percent", 105);
        getActivity().runOnUiThread(() -> {
            try {
                float scale = getContext().getResources().getConfiguration().fontScale;
                getBridge().getWebView().getSettings().setTextZoom(Math.round(Math.max(1f, scale) * Math.max(70, Math.min(160, pct))));
            } catch (Exception ignored) {
            }
            call.resolve();
        });
    }

    @PluginMethod
    public void setBarColor(final PluginCall call) {
        final String color = call.getString("color", "#f3f4f1");
        getActivity().runOnUiThread(() -> {
            try {
                View root = (View) getBridge().getWebView().getParent();
                root.setBackgroundColor(Color.parseColor(color));
            } catch (Exception ignored) {
            }
            call.resolve();
        });
    }

    @PluginMethod
    public void shareWhatsApp(PluginCall call) {
        String b64 = call.getString("base64", "");
        String text = call.getString("text", "");
        String phone = call.getString("phone", "");
        String filename = call.getString("filename", "tagihan.png");
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            if (b64 != null && !b64.isEmpty()) {
                File f = writeCache(b64, filename);
                Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
                i.setType("image/png");
                i.putExtra(Intent.EXTRA_STREAM, uri);
                i.setClipData(ClipData.newRawUri("", uri));
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                i.setType("text/plain");
            }
            if (text != null && !text.isEmpty()) i.putExtra(Intent.EXTRA_TEXT, text);
            String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
            if (!digits.isEmpty()) i.putExtra("jid", digits + "@s.whatsapp.net");
            String pkg = installed(WA) ? WA : (installed(WA_BIZ) ? WA_BIZ : null);
            JSObject r = new JSObject();
            if (pkg != null) {
                i.setPackage(pkg);
                getActivity().startActivity(i);
                r.put("app", pkg);
            } else {
                getActivity().startActivity(Intent.createChooser(i, "Kirim tagihan"));
                r.put("app", "chooser");
            }
            call.resolve(r);
        } catch (Exception e) {
            call.reject(e.getMessage() == null ? "Tidak bisa membuka WhatsApp" : e.getMessage());
        }
    }

    @PluginMethod
    public void saveFile(PluginCall call) {
        String b64 = call.getString("base64", "");
        String name = call.getString("filename", "split-bill");
        String mime = call.getString("mime", "application/octet-stream");
        boolean image = mime != null && mime.startsWith("image/");
        try {
            byte[] data = Base64.decode(b64, Base64.DEFAULT);
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, image ? "Pictures/Split Bill" : "Download/Split Bill");
                Uri col = image ? MediaStore.Images.Media.EXTERNAL_CONTENT_URI : MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                Uri u = getContext().getContentResolver().insert(col, v);
                if (u == null) throw new Exception("Folder penyimpanan tidak tersedia");
                OutputStream o = getContext().getContentResolver().openOutputStream(u);
                if (o == null) throw new Exception("File tidak bisa dibuat");
                try {
                    o.write(data);
                } finally {
                    o.close();
                }
            } else {
                File dir = getContext().getExternalFilesDir(image ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS);
                File f = new File(dir, name);
                FileOutputStream o = new FileOutputStream(f);
                try {
                    o.write(data);
                } finally {
                    o.close();
                }
            }
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage() == null ? "File tidak bisa disimpan" : e.getMessage());
        }
    }
}
