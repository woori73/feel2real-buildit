package kr.co.feel2real.codi;

import android.content.ContentResolver;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONObject;

/** Stream the granted content URI after consent. Credentials go only to the current Codi origin. */
final class MeetingUpload {
  static String format(String mime) {
    if (mime == null) return null;
    return switch (mime) {
      case "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a";
      case "audio/mpeg", "audio/mp3" -> "mp3";
      case "video/webm", "audio/webm" -> "webm";
      case "video/mp4" -> "mp4";
      default -> null;
    };
  }

  static String send(
      ContentResolver resolver,
      Uri source,
      String format,
      String origin,
      String business,
      String cookie,
      String form)
      throws Exception {
    long length = -1;
    try (var rows = resolver.query(source, new String[] {OpenableColumns.SIZE}, null, null, null)) {
      if (rows != null && rows.moveToFirst() && !rows.isNull(0)) length = rows.getLong(0);
    }
    if (length < 8 || length > 2147483648L) throw new IOException();
    String base = origin + "/api/dashboard/codi-agent/meeting-records/" + business;
    var req =
        new JSONObject()
            .put("consent", true)
            .put("studentLesson", false)
            .put("format", format)
            .put("bytes", length);
    if (form != null) req.put("formId", UUID.fromString(form).toString());
    var ticket = post(base, origin, cookie, req);
    String id = UUID.fromString(ticket.getString("id")).toString();
    URL url = new URL(ticket.getString("uploadUrl"));
    if (!url.getProtocol().equals("https") || !url.getHost().endsWith(".amazonaws.com"))
      throw new IOException();
    var put = (HttpURLConnection) url.openConnection();
    try {
      put.setInstanceFollowRedirects(false);
      put.setConnectTimeout(20000);
      put.setReadTimeout(120000);
      put.setRequestMethod("PUT");
      put.setDoOutput(true);
      put.setFixedLengthStreamingMode(length);
      try (var in = resolver.openInputStream(source);
          var out = put.getOutputStream()) {
        if (in == null) throw new IOException();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
      }
      if (put.getResponseCode() / 100 != 2) throw new IOException();
    } finally {
      put.disconnect();
    }
    post(base + "/" + id + "/uploaded", origin, cookie, new JSONObject());
    return id;
  }

  private static JSONObject post(String url, String origin, String cookie, JSONObject body)
      throws Exception {
    var conn = (HttpURLConnection) new URL(url).openConnection();
    try {
      conn.setInstanceFollowRedirects(false);
      conn.setRequestMethod("POST");
      conn.setDoOutput(true);
      conn.setRequestProperty("Origin", origin);
      conn.setRequestProperty("Cookie", cookie);
      conn.setRequestProperty("Content-Type", "application/json");
      conn.setConnectTimeout(20000);
      conn.setReadTimeout(30000);
      try (var out = conn.getOutputStream()) {
        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
      }
      if (conn.getResponseCode() / 100 != 2) throw new IOException();
      var bytes = new ByteArrayOutputStream();
      try (var in = conn.getInputStream()) {
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
          if (bytes.size() + n > 65536) throw new IOException();
          bytes.write(buf, 0, n);
        }
      }
      return bytes.size() == 0 ? new JSONObject() : new JSONObject(bytes.toString("UTF-8"));
    } finally {
      conn.disconnect();
    }
  }
}
