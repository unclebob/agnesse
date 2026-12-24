package agnesse.results;

import agnesse.testsystems.slim.results.SlimFailure;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * One Slim server record per start. Nested page-driver runs announce
 * themselves as JSON lines on the outer server's stdout; those lines become
 * their own records instead of being pasted into the parent.
 */
final class ServerTranscript {
  private final List<ServerLog> servers = new ArrayList<>();
  private ServerLog active;

  synchronized void commandStarted(String name, String command) {
    active = open(name, command);
  }

  synchronized ServerLog start(String name, String command) {
    return open(name, command);
  }

  synchronized void stdOut(String output) {
    append(active(), output, true);
  }

  synchronized void stdErr(String output) {
    append(active(), output, false);
  }

  synchronized void stdOut(ServerLog server, String output) {
    append(server, output, true);
  }

  synchronized void stdErr(ServerLog server, String output) {
    append(server, output, false);
  }

  synchronized void exitCode(int exitCode) {
    active().exitCode = exitCode;
  }

  synchronized void exitCode(ServerLog server, int exitCode) {
    server.exitCode = exitCode;
  }

  synchronized void exception(Throwable error, SlimFailure launchFailure) {
    exception(target(active()), error, launchFailure);
  }

  synchronized void exception(ServerLog server, Throwable error, SlimFailure launchFailure) {
    ServerLog target = target(server);
    target.exceptions.add(error.toString());
    if (launchFailure != null) {
      target.launchFailure = launchFailure;
    }
  }

  synchronized void flush() {
    for (ServerLog server : servers) {
      drain(server, true);
      drain(server, false);
      keepRemainder(server, true);
      keepRemainder(server, false);
    }
  }

  synchronized List<JSONObject> toJson() {
    List<JSONObject> json = new ArrayList<>();
    for (ServerLog server : servers) {
      json.add(server.json());
    }
    return json;
  }

  private void append(ServerLog server, String output, boolean fromOut) {
    StringBuilder buffer = fromOut ? server.pendingOut : server.pendingErr;
    buffer.append(output);
    drain(server, fromOut);
  }

  private void drain(ServerLog server, boolean fromOut) {
    StringBuilder buffer = fromOut ? server.pendingOut : server.pendingErr;
    int end = buffer.indexOf("\n");
    while (end >= 0) {
      String line = buffer.substring(0, end);
      buffer.delete(0, end + 1);
      accept(server, line, fromOut);
      end = buffer.indexOf("\n");
    }
  }

  private void keepRemainder(ServerLog server, boolean fromOut) {
    StringBuilder buffer = fromOut ? server.pendingOut : server.pendingErr;
    if (buffer.length() == 0) {
      return;
    }
    accept(server, buffer.toString(), fromOut);
    buffer.setLength(0);
  }

  private void accept(ServerLog server, String line, boolean fromOut) {
    if (fromOut && frame(server, line)) {
      return;
    }
    StringBuilder sink = fromOut ? server.stdout : server.stderr;
    sink.append(line);
    sink.append('\n');
  }

  private boolean frame(ServerLog server, String line) {
    if (!line.contains("\"agnesseLog\"")) {
      return false;
    }
    try {
      apply(server, new JSONObject(line));
      return true;
    } catch (JSONException ignored) {
      return false;
    }
  }

  private void apply(ServerLog server, JSONObject frame) {
    switch (frame.getString("agnesseLog")) {
      case "start" -> server.nested.push(open(frame.optString("name"), frame.optString("command")));
      case "stdout" -> target(server).stdout.append(frame.optString("text"));
      case "stderr" -> target(server).stderr.append(frame.optString("text"));
      case "exit" -> exitNested(server, frame.optInt("code"));
      case "exception" -> target(server).exceptions.add(frame.optString("text"));
      default -> { }
    }
  }

  private void exitNested(ServerLog server, int code) {
    ServerLog nested = server.nested.isEmpty() ? server : server.nested.pop();
    nested.exitCode = code;
  }

  private ServerLog target(ServerLog server) {
    return server.nested.isEmpty() ? server : server.nested.peek();
  }

  private ServerLog active() {
    if (active == null) {
      active = open("slim", "");
    }
    return active;
  }

  private ServerLog open(String name, String command) {
    ServerLog server = new ServerLog(name == null ? "" : name);
    server.command.append(command == null ? "" : command);
    servers.add(server);
    return server;
  }

  static final class ServerLog {
    private final String name;
    private final StringBuilder command = new StringBuilder();
    private final StringBuilder stdout = new StringBuilder();
    private final StringBuilder stderr = new StringBuilder();
    private final StringBuilder pendingOut = new StringBuilder();
    private final StringBuilder pendingErr = new StringBuilder();
    private final Deque<ServerLog> nested = new ArrayDeque<>();
    private final List<String> exceptions = new ArrayList<>();
    private Integer exitCode;
    private SlimFailure launchFailure;

    private ServerLog(String name) {
      this.name = name;
    }

    private JSONObject json() {
      JSONObject server = new JSONObject();
      server.put("name", name);
      server.put("command", command.toString());
      server.put("exitCode", exitCode == null ? JSONObject.NULL : exitCode);
      server.put("stdout", stdout.toString());
      server.put("stderr", stderr.toString());
      server.put("exceptions", new JSONArray(exceptions));
      server.put("launchFailure", launchFailure == null ? JSONObject.NULL : BlockJson.errorJson(launchFailure));
      return server;
    }
  }
}
