package crquant.ui

import java.nio.file.{Files, Path, Paths}
import munit.FunSuite

class DataDashboardIntegration extends FunSuite:

  test("data dashboard json when qlib_bin present") {
    val root = Files.createTempDirectory("crq-dash")
    val qlib = Paths.get(System.getProperty("user.home"), "Downloads/qlib_bin")
    assume(Files.isDirectory(qlib), "skip: no ~/Downloads/qlib_bin")
    val json = DataDashboard.json(root)
    assert(json.contains("\"qlib\""), clue = json.take(200))
    assert(json.contains("calendarDays"), clue = json)
    assert(json.contains("\"categories\""), clue = json)
    assert(json.contains("market_daily"), clue = json)
    assert(json.contains("\"config\""), clue = json)
  }
