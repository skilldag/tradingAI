package crquant.ui

import com.sun.net.httpserver.{HttpExchange, HttpHandler, HttpServer}
import java.io.OutputStream
import java.net.InetSocketAddress
import java.nio.file.{Path, Paths}

/** 本地 Web 控制台：JDK HttpServer + QuantActions */
object LocalUiServer:

  val DefaultPort: Int = 8765

  def start(port: Int = DefaultPort): Unit =
    val root = Paths.get(sys.props.getOrElse("user.dir", "."))
    val server =
      try HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0)
      catch case _: java.net.BindException =>
        System.err.println(
          s"端口 $port 已被占用。结束旧 UI 或换端口: PORT=8766 make run / ./scripts/crquant-ui.sh 8766"
        )
        System.err.println(s"  查看占用: lsof -i :$port")
        sys.exit(1)
    server.createContext("/", new StaticHandler())
    server.createContext("/api/state", new StateHandler(root))
    server.createContext("/api/run", new RunHandler(root))
    server.createContext("/api/pending", new PendingListHandler())
    server.createContext("/api/confirm", new ConfirmHandler(root))
    server.createContext("/api/reject", new RejectHandler())
    server.createContext("/api/agent/chat", new AgentChatHandler(root))
    server.createContext("/api/agent/chat/stream", new AgentChatStreamHandler(root))
    val sessionHandler = new AgentSessionHandler()
    server.createContext("/api/agent/session", sessionHandler)
    server.createContext("/api/agent/session/new", sessionHandler)
    server.createContext("/api/agent/session/merge", sessionHandler)
    server.createContext("/api/plan", new PlanApiHandler(root))
    server.createContext("/api/workshop/capabilities", new WorkshopCapabilitiesHandler(root))
    server.createContext("/api/workshop/validate", new WorkshopValidateHandler(root))
    server.setExecutor(null)
    server.start()
    println(s"crquant UI (Scala): http://127.0.0.1:$port/")
    println("Ctrl+C 退出")
    Thread.currentThread().join()

  // ==================== HTTP handlers ====================

  private final class StaticHandler extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      val path = ex.getRequestURI.getPath
      if path != "/" && path != "/index.html" then
        respond(ex, 404, "text/plain", "not found")
      else
        val stream = getClass.getResourceAsStream("/ui/index.html")
        if stream == null then respond(ex, 500, "text/plain", "missing /ui/index.html")
        else
          val bytes = stream.readAllBytes()
          stream.close()
          respond(ex, 200, "text/html; charset=utf-8", bytes)

  private final class StateHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "GET" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        respond(ex, 200, "application/json", UiBackend.stateJson(root))

  private final class RunHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "POST" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        respond(ex, 200, "application/json", UiBackend.runAction(root, body))

  private final class PendingListHandler extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "GET" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        respond(ex, 200, "application/json", UiBackend.pendingListJson)

  private final class ConfirmHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "POST" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        val id   = UiJson.field(body, "pendingId").getOrElse("")
        respond(ex, 200, "application/json", UiBackend.confirm(root, id))

  private final class RejectHandler extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "POST" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        val id   = UiJson.field(body, "pendingId").getOrElse("")
        respond(ex, 200, "application/json", UiBackend.reject(id))

  private final class WorkshopCapabilitiesHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "GET" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        respond(ex, 200, "application/json", UiBackend.workshopCapabilitiesJson)

  private final class WorkshopValidateHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "POST" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        respond(ex, 200, "application/json", UiBackend.workshopValidateJson(root, body))

  def respondJson(ex: HttpExchange, code: Int, body: String): Unit =
    respond(ex, code, "application/json", body)

  private def respond(ex: HttpExchange, code: Int, contentType: String, body: String): Unit =
    respond(ex, code, contentType, body.getBytes("UTF-8"))

  private def respond(ex: HttpExchange, code: Int, contentType: String, bytes: Array[Byte]): Unit =
    ex.getResponseHeaders.add("Content-Type", contentType)
    ex.sendResponseHeaders(code, bytes.length)
    val os: OutputStream = ex.getResponseBody
    os.write(bytes)
    os.close()
