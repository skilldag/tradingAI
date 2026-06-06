package crquant.script

import crquant.ui.StrategyBackend
import crquant.workshop.StrategyCatalog
import munit.FunSuite
import java.nio.file.Files

class UserStrategyCreateIntegration extends FunSuite:

  test("user strategy create list read write and starter"):
    val root     = Files.createTempDirectory("crq-user-strategy")
    val dataRoot = root.resolve("data")
    val id       = "my_momentum"

    val created = UserStrategyStore.create(dataRoot, "我的动量", id = Some(id))
    assert(created.isRight)
    assert(UserStrategyStore.exists(dataRoot, id))

    val scPath = StrategySourceStore.userPath(dataRoot, id)
    assert(Files.exists(scPath))
    val starter = StrategySourceStore.starterText()
    assert(Files.readString(scPath).contains("StrategyLifecycle"))
    assert(starter.contains("StrategyLifecycle"))
    assert(starter.contains("策略脚本"), s"starter UTF-8 corrupt: ${starter.take(80)}")

    val listJson = StrategyBackend.listJson(root)
    assert(listJson.contains(id))
    assert(listJson.contains(""""isUser":true"""))

    assert(StrategyCatalog.resolve(dataRoot, id).isDefined)
    assert(StrategySourceStore.knownIds(root).contains(id))

    val custom = starter.replace("ctx.params.topK = 5", "ctx.params.topK = 3")
    assert(StrategySourceStore.write(root, id, custom).isRight)
    assert(StrategySourceStore.read(root, id).exists(_.contains("topK = 3")))

    val autoJson = StrategyBackend.createJson(root, """{"title":"自动 id 策略"}""")
    assert(autoJson.contains(""""ok":true"""))
    assert(autoJson.contains(""""id":"s_"""))

    val createJson = StrategyBackend.createJson(root, """{"id":"dup_test","title":"Dup"}""")
    assert(createJson.contains(""""ok":true"""))
    assert(UserStrategyStore.validateNewId("dup_test", dataRoot).isLeft)

    assert(StrategySourceStore.resetToStarter(root, id).isRight)
    assert(StrategySourceStore.read(root, id).exists(_.contains("topK = 5")))
