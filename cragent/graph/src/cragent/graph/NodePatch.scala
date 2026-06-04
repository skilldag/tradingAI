package cragent.graph

final case class NodePatch(
    id: String,
    title: Option[String] = None,
    description: Option[String] = None,
    dependencies: Option[List[String]] = None,
)
