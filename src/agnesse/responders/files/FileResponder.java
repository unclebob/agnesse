// Copyright (C) 2003-2009 by Object Mentor, Inc. All rights reserved.
// Released under the terms of the CPL Common Public License version 1.0.
package agnesse.responders.files;

import agnesse.Responder;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.FileNameMap;
import java.net.URLConnection;
import java.net.URLDecoder;
import java.text.ParseException;
import java.util.Date;

import agnesse.util.Clock;
import agnesse.wiki.PathParser;
import util.FileUtil;
import util.StreamReader;
import agnesse.AgNesseContext;
import agnesse.http.InputStreamResponse;
import agnesse.http.Request;
import agnesse.http.Response;
import agnesse.http.SimpleResponse;
import agnesse.responders.ErrorResponder;
import agnesse.responders.NotFoundResponder;

public class FileResponder implements Responder {
  // 1000-trick: remove milliseconds.
  private static final Date LAST_MODIFIED_FOR_RESOURCES = new Date((Clock.currentTimeInMillis() / 1000) * 1000);

  private static final int RESOURCE_SIZE_LIMIT = 262144 * 2;
  private static final FileNameMap fileNameMap = URLConnection.getFileNameMap();
  String resource;
  File requestedFile;
  Date lastModifiedDate;

  @Override
  public Response makeResponse(AgNesseContext context, Request request) throws Exception {
    String rootPath = context.getRootPagePath();
    try {
      resource = URLDecoder.decode(request.getResource(), FileUtil.CHARENCODING);
    } catch (UnsupportedEncodingException e) {
      return new ErrorResponder(e).makeResponse(context, request);
    }

    requestedFile = new File(rootPath, resource);

    if (!isInFilesDirectory(new File(rootPath), requestedFile)) {
      return new ErrorResponder("Invalid path: " + resource).makeResponse(context, request);
    } else if (requestedFile.isDirectory()) {
      return new DirectoryResponder(resource, requestedFile).makeResponse(context, request);
    }
    if (requestedFile.exists()) {
      return makeFileResponse(request);
    } else if (canLoadFromClasspath()) {
      return makeClasspathResponse(context, request);
    } else {
      return new NotFoundResponder().makeResponse(context, request);
    }
  }

  private boolean canLoadFromClasspath() {
    return resource.startsWith("files/agnesse/");
  }

  private Response makeClasspathResponse(AgNesseContext context, Request request) throws Exception {

    determineLastModifiedInfo(LAST_MODIFIED_FOR_RESOURCES);

    if (isNotModified(request))
      return createNotModifiedResponse();

    String classpathResource = "/agnesse/resources/" + resource.substring("files/agnesse/".length());
    InputStream input;

    input = Thread.currentThread().getContextClassLoader().getResourceAsStream(classpathResource);

    if (input == null) {
      //remove leading slash so path will work with resources inside a JAR file
      while (classpathResource.startsWith("/")) {
        classpathResource = classpathResource.substring(1);
      }
      input = Thread.currentThread().getContextClassLoader().getResourceAsStream(classpathResource);
    }
    if (input == null) {
      return new NotFoundResponder().makeResponse(context, request);
    }
    StreamReader reader = new StreamReader(input);
    // Set a hard limit on the amount of data that can be read:
    byte[] content = reader.readBytes(RESOURCE_SIZE_LIMIT);
    SimpleResponse response = new SimpleResponse();
    response.setContent(content);
    setContentType(classpathResource, response);
    lastModifiedDate = LAST_MODIFIED_FOR_RESOURCES;
    response.setLastModifiedHeader(lastModifiedDate);

    return cached(response);
  }

  private Response makeFileResponse(Request request) throws FileNotFoundException {
    InputStreamResponse response = new InputStreamResponse();
    determineLastModifiedInfo(new Date(requestedFile.lastModified()));

    if (isNotModified(request))
      return createNotModifiedResponse();
    else {
      response.setBody(requestedFile);
      setContentType(requestedFile.getName(), response);
      response.setLastModifiedHeader(lastModifiedDate);
    }
    return cached(response);
  }

  private boolean isNotModified(Request request) {
    if (request.hasHeader("If-Modified-Since")) {
      String queryDateString = request.getHeader("If-Modified-Since");
      try {
        Date queryDate = Response.makeStandardHttpDateFormat().parse(queryDateString);
        if (!queryDate.before(lastModifiedDate))
          return true;
      } catch (ParseException e) {
        //Some browsers use local date formats that we can't parse.
        //So just ignore this exception if we can't parse the date.
      }
    }
    return false;
  }

  private Response createNotModifiedResponse() {
    Response response = new SimpleResponse();
    response.notModified(lastModifiedDate, Clock.currentDate());
    return cached(response);
  }

  /** Revalidate on every use so a restart cannot leave a stale stylesheet or script. */
  private static Response cached(Response response) {
    response.addHeader("Cache-Control", "no-cache");
    return response;
  }

  private void determineLastModifiedInfo(Date lastModified) {
    // remove milliseconds
    lastModifiedDate = new Date((lastModified.getTime() / 1000) * 1000);
  }

  private void setContentType(String filename, Response response) {
    String contentType = getContentType(filename);
    response.setContentType(contentType);
  }

  public static String getContentType(String filename) {
    return contentType(filename, fileNameMap.getContentTypeFor(filename));
  }

  static String contentType(String filename, String fromMap) {
    if (fromMap != null) {
      return fromMap;
    }
    return contentTypeForExtension(filename);
  }

  private static String contentTypeForExtension(String filename) {
    String[] suffixes = {".css", ".js", ".jar", ".jpg", ".jpeg", ".png", ".gif", ".svg"};
    String[] types = {
      "text/css", "text/javascript", "application/x-java-archive", "image/jpeg",
      "image/jpeg", "image/png", "image/gif", "image/svg+xml"
    };
    for (int i = 0; i < suffixes.length; i++) {
      if (filename.endsWith(suffixes[i])) {
        return types[i];
      }
    }
    return "text/plain";
  }

  public static boolean isInFilesDirectory(File rootPath, File file) throws IOException {
    return isInSubDirectory(new File(rootPath, PathParser.FILES).getCanonicalFile(),
      file.getCanonicalFile());
  }

  public static boolean isInFilesAgNesseDirectory(File rootPath, File file) throws IOException {
    return isInSubDirectory(new File(new File(rootPath, PathParser.FILES), "agnesse").getCanonicalFile(),
      file.getCanonicalFile());
  }

  private static boolean isInSubDirectory(File dir, File file) {
    return file != null && (file.equals(dir) || isInSubDirectory(dir, file.getParentFile()));
  }

}
