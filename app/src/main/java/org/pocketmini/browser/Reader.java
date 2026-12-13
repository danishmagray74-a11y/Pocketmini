package org.pocketmini.browser;

import android.text.TextUtils;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Reader {
  static final class Result {
    long original, packed;
    String html, name;
  }

  static byte[] limited(InputStream in, int limit) throws IOException {
    try (InputStream stream = in;
        ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
      byte[] block = new byte[8192];
      int n;
      while ((n = stream.read(block)) != -1) {
        if (buf.size() + n > limit) throw new IOException("Too large");
        buf.write(block, 0, n);
      }
      return buf.toByteArray();
    }
  }

  static Result fetch(String endpoint, String url, int quality) throws Exception {
    HttpsURLConnection c = (HttpsURLConnection) new URL(endpoint).openConnection();
    c.setDoOutput(true);
    c.setRequestMethod("POST");
    c.setInstanceFollowRedirects(false);
    c.setConnectTimeout(12000);
    c.setReadTimeout(25000);
    c.setUseCaches(false);
    c.setRequestProperty("Content-Type", "application/json");
    c.setRequestProperty("Accept-Encoding", "gzip");
    try {
      try (OutputStream out = c.getOutputStream()) {
        out.write(
            new JSONObject()
                .put("url", url)
                .put("quality", quality)
                .toString()
                .getBytes(StandardCharsets.UTF_8));
      }
      if (c.getResponseCode() != 200) throw new IOException("Service error");
      byte[] bytes = limited(c.getInputStream(), 3 * 1024 * 1024);
      Result result = new Result();
      result.packed = bytes.length;
      if ("gzip".equalsIgnoreCase(c.getContentEncoding()))
        bytes = limited(new GZIPInputStream(new ByteArrayInputStream(bytes)), 5 * 1024 * 1024);
      JSONObject obj = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
      result.name = obj.getString("title");
      result.original = obj.getLong("original");
      // Treat all returned content as untrusted, even when the user owns the server.
      StringBuilder html =
          new StringBuilder(
              "<!doctype html><meta name=viewport content='width=device-width'><meta"
                  + " http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src"
                  + " data:; style-src 'unsafe-inline'\"><style>body{font:16px"
                  + " sans-serif;overflow-wrap:anywhere}img{max-width:100%}h1{font-size:21px}p{margin:.6em"
                  + " 0}a{color:#004fc0}</style><h1>");
      html.append(TextUtils.htmlEncode(result.name)).append("</h1>");
      JSONArray tokens = obj.getJSONArray("items");
      for (int i = 0; i < tokens.length(); i++) {
        JSONArray part = tokens.getJSONArray(i);
        String value = part.getString(1);
        switch (part.getString(0)) {
          case "p":
            html.append("<p>");
            break;
          case "t":
            html.append(TextUtils.htmlEncode(value)).append(" ");
            break;
          case "a":
            if (Library.web(value))
              html.append("<a href=\"")
                  .append(TextUtils.htmlEncode(value))
                  .append("\">")
                  .append(TextUtils.htmlEncode(part.optString(2)))
                  .append("</a> ");
            break;
          case "i":
            if (quality > 0)
              html.append("<img src=\"data:image/jpeg;base64,")
                  .append(TextUtils.htmlEncode(value))
                  .append("\">");
            break;
        }
      }
      result.html = html.toString();
      return result;
    } finally {
      c.disconnect();
    }
  }

  static String reduce(int quality) {
    return "(()=>{const w="
        + (quality == 1 ? 240 : 560)
        + ",q="
        + (quality == 1 ? 0.30 : 0.63)
        + ";let i=0;const pics=Array.from(document.images).slice(0,60);function"
        + " next(){if(i>=pics.length)return;const"
        + " a=pics[i++];try{if(a.complete&&a.naturalWidth>w&&a.naturalHeight/a.naturalWidth<5&&new"
        + " URL(a.currentSrc).origin===location.origin){const"
        + " cv=document.createElement('canvas');cv.width=w;cv.height=Math.max(1,Math.round(w*a.naturalHeight/a.naturalWidth));const"
        + " ctx=cv.getContext('2d');ctx.fillStyle='white';ctx.fillRect(0,0,w,cv.height);ctx.drawImage(a,0,0,w,cv.height);"
        + "if(!a.getAttribute('width'))a.width=a.width;a.removeAttribute('srcset');a.src=cv.toDataURL('image/jpeg',q)}}catch(e){}setTimeout(next,24)}next()})()";
  }
}
