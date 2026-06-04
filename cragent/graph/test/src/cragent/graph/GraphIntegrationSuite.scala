package cragent.graph

import org.scalatest.funsuite.AnyFunSuite

class GraphIntegrationSuite extends AnyFunSuite:

  test("plan parse, DAG build, and linear executor flow") {
    val raw =
      """{"goal":"test goal","tasks":[{"id":"A","title":"First","description":""},{"id":"B","title":"Second","description":"","depends_on":["A"]}]}"""
    val plan = TaskPlan.parse(raw)
    assert(plan.goal == "test goal")
    assert(plan.tasks.size == 2)
    assert(plan.tasks.last.dependsOn == List("A"))

    val graph = new ExecutionGraph()
    plan.tasks.foreach { pt =>
      graph.addNode(
        Node(
          id = pt.id,
          title = pt.title,
          description = pt.description,
          dependencies = pt.dependsOn,
          priority = pt.priority,
          toolBinding = ToolBinding(toolNames = pt.toolNames),
        ),
      )
    }
    val deps = plan.tasks.filter(_.dependsOn.nonEmpty).map(pt => pt.id -> pt.dependsOn).toMap
    if deps.nonEmpty then graph.addDependencies(deps)
    assert(graph.allNodes.size == 2)
    assert(graph.allEdges.size == 1)
    graph.validateAcyclic()

    val executor = new GraphExecutor()
    executor.registerHandler(
      NodeType.Task,
      new NodeHandler:
        override def execute(node: Node, context: GraphContext): NodeResult =
          NodeResult(success = true, output = s"done:${node.id}"),
    )
    val result = executor.execute(graph, GraphContext(graph))
    assert(result.success)
    assert(result.completed == 2)
  }
