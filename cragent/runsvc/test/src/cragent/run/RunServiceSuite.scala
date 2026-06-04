package cragent.run

import cragent.config.AgentConfig
import cragent.graph.*
import cragent.openai.OpenAIClient
import cragent.tool.ToolRegistry
import org.scalatest.funsuite.AnyFunSuite

import scala.concurrent.duration.*
import scala.concurrent.ExecutionContext.Implicits.global

class RunServiceSuite extends AnyFunSuite:

  test("runs lifecycle: create, edit plan, confirm, execute") {
    val store = new RunStore()
    val events = new EventBus()
    val config = AgentConfig(apiKey = "test-key")
    val client = new OpenAIClient(config)
    val registry = new ToolRegistry()
    val graphAgent = new GraphAgent(config, client, registry)

    val planProvider: String => (TaskPlan, ExecutionGraph) = goal =>
      val plan = TaskPlan(
        goal = goal,
        tasks = List(
          PlannedTask(id = "t1", title = "Read source", description = "read files"),
          PlannedTask(
            id = "t2",
            title = "Write doc",
            description = "write readme",
            dependsOn = List("t1"),
          ),
        ),
      )
      val graph = new ExecutionGraph()
      plan.tasks.foreach { pt =>
        graph.addNode(
          Node(
            id = pt.id,
            title = pt.title,
            description = pt.description,
            dependencies = pt.dependsOn,
            priority = pt.priority,
          ),
        )
      }
      graph.addDependencies(Map("t2" -> List("t1")))
      graph.planningState = PlanningState.PlanValidation
      (plan, graph)

    val handlerFactory: () => NodeHandler = () =>
      new NodeHandler:
        override def execute(node: Node, context: GraphContext): NodeResult =
          NodeResult(success = true, output = s"done:${node.id}")

    val service = new RunService(
      store,
      events,
      graphAgent,
      planProvider = Some(planProvider),
      handlerFactory = Some(handlerFactory),
    )

    val run = service.create("generate readme")
    assert(Set(RunState.Created, RunState.Planning).contains(store.get(run.id).state))

    waitForState(store, run.id, RunState.AwaitingConfirm)

    val planned = store.get(run.id)
    assert(planned.graph.get.allNodes.size == 2)

    service.updatePlan(run.id, List(NodePatch(id = "t2", title = Some("Write README draft"))))
    assert(store.get(run.id).graph.get.getNode("t2").title == "Write README draft")

    service.confirm(run.id)
    waitForState(store, run.id, RunState.Completed)

    val finalRun = store.get(run.id)
    assert(finalRun.state == RunState.Completed)
    assert(finalRun.nodeOutputs.get("t1").contains("done:t1"))
    assert(finalRun.nodeOutputs.get("t2").contains("done:t2"))
    assert(finalRun.summary.get.contains("Plan:"))
  }

  private def waitForState(store: RunStore, id: String, target: RunState, timeout: Duration = 5.seconds): Unit =
    val deadline = System.nanoTime() + timeout.toNanos
    var found = false
    while System.nanoTime() < deadline && !found do
      val run = store.get(id)
      if run.state == target then found = true
      else if run.state == RunState.Error || run.state == RunState.Cancelled then
        fail(s"unexpected terminal state ${run.state}: ${run.error}")
      else Thread.sleep(50)
    if !found then fail(s"timeout waiting for $target, got ${store.get(id).state}")
