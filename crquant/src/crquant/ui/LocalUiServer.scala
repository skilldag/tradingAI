package crquant.ui

import com.sun.net.httpserver.{HttpExchange, HttpHandler, HttpServer}
import java.io.OutputStream
import java.net.InetSocketAddress
import java.nio.file.{Path, Paths}
import java.util.concurrent.Executors

/** 本地 Web 控制台：JDK HttpServer + QuantActions */
object LocalUiServer:

  val DefaultPort: Int = 8765

  def start(port: Int = DefaultPort): Unit =
    val root = Paths.get(sys.props.getOrElse("user.dir", "."))
    val server =
      try HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0)
      catch case _: java.net.BindException =>
        System.err.println(
          s"端口 $port 已被占用。结束旧 UI 或换端口: make stop / PORT=8766 make run"
        )
        System.err.println(s"  查看占用: lsof -i :$port")
        sys.exit(1)
    server.createContext("/", new StaticHandler())
    server.createContext("/api/state", new StateHandler(root))
    server.createContext("/api/run", new RunHandler(root))
    server.createContext("/api/pending", new PendingListHandler(root))
    server.createContext("/api/confirm", new ConfirmHandler(root))
    server.createContext("/api/reject", new RejectHandler(root))
    server.createContext("/api/agent/chat", new AgentChatHandler(root))
    server.createContext("/api/agent/chat/stream", new AgentChatStreamHandler(root))
    val sessionHandler = new AgentSessionHandler()
    server.createContext("/api/agent/session", sessionHandler)
    server.createContext("/api/agent/session/new", sessionHandler)
    server.createContext("/api/agent/session/merge", sessionHandler)
    server.createContext("/api/agent/session/activate", sessionHandler)
    server.createContext("/api/agent/session/scope", sessionHandler)
    server.createContext("/api/agent/session/reset", sessionHandler)
    server.createContext("/api/plan", new PlanApiHandler(root))
    server.createContext("/api/workshop/capabilities", new WorkshopCapabilitiesHandler(root))
    server.createContext("/api/workshop/validate", new WorkshopValidateHandler(root))
    server.createContext("/api/data/dashboard", new DataDashboardHandler(root))
    server.createContext("/api/research", new ResearchHandler(root))
    server.createContext("/api/strategies", new StrategyHandler(root))
    server.setExecutor(Executors.newCachedThreadPool())
    server.start()
    println(s"crquant UI (Scala): http://127.0.0.1:$port/")
    println(s"数据总览: http://127.0.0.1:$port/data")
    println(s"研究记录: http://127.0.0.1:$port/research")
    println(s"策略目录: http://127.0.0.1:$port/strategies")
    println("Ctrl+C 退出")
    Thread.currentThread().join()

  // ==================== HTTP handlers ====================

  private final class StaticHandler extends HttpHandler:
    private val pages = Map(
      "/"              -> "/ui/index.html",
      "/index.html"    -> "/ui/index.html",
      "/data"          -> "/ui/data.html",
      "/data.html"     -> "/ui/data.html",
      "/research"      -> "/ui/research.html",
      "/research.html" -> "/ui/research.html",
      "/strategies"      -> "/ui/strategies.html",
      "/strategies.html" -> "/ui/strategies.html",
      "/strategy"        -> "/ui/strategy.html",
      "/strategy.html"   -> "/ui/strategy.html",
    )

    def handle(ex: HttpExchange): Unit =
      val path = ex.getRequestURI.getPath
      pages.get(path) match
        case Some(resource) => serveClasspath(ex, resource, "text/html; charset=utf-8")
        case None if path.startsWith("/assets/") =>
          val resource = "/ui" + path
          serveClasspath(ex, resource, contentTypeFor(path))
        case None => respond(ex, 404, "text/plain", "not found")

    private def contentTypeFor(path: String): String =
      if path.endsWith(".css") then "text/css; charset=utf-8"
      else if path.endsWith(".js") then "application/javascript; charset=utf-8"
      else "application/octet-stream"

    private def serveClasspath(ex: HttpExchange, resource: String, contentType: String): Unit =
      val stream = getClass.getResourceAsStream(resource)
      if stream == null then respond(ex, 404, "text/plain", s"not found: $resource")
      else
        val bytes = stream.readAllBytes()
        stream.close()
        respond(ex, 200, contentType, bytes)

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

  private final class PendingListHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "GET" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        respond(ex, 200, "application/json", UiBackend.pendingListJson(root))

  private final class ConfirmHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "POST" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        val id   = UiJson.field(body, "pendingId").getOrElse("")
        respond(ex, 200, "application/json", UiBackend.confirm(root, id))

  private final class RejectHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "POST" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        val id   = UiJson.field(body, "pendingId").getOrElse("")
        respond(ex, 200, "application/json", UiBackend.reject(root, id))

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

  private final class DataDashboardHandler(root: Path) extends HttpHandler:
    def handle(ex: HttpExchange): Unit =
      if ex.getRequestMethod != "GET" then
        respond(ex, 405, "application/json", """{"error":"method not allowed"}""")
      else
        respond(ex, 200, "application/json", DataDashboard.json(root))

  def respondJson(ex: HttpExchange, code: Int, body: String): Unit =
    respond(ex, code, "application/json; charset=utf-8", body)

  private def respond(ex: HttpExchange, code: Int, contentType: String, body: String): Unit =
    respond(ex, code, contentType, body.getBytes("UTF-8"))

  private def respond(ex: HttpExchange, code: Int, contentType: String, bytes: Array[Byte]): Unit =
    ex.getResponseHeaders.add("Content-Type", contentType)
    ex.sendResponseHeaders(code, bytes.length)
    val os: OutputStream = ex.getResponseBody
    os.write(bytes)
    os.close()
