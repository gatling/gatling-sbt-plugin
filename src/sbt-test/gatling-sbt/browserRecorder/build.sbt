enablePlugins(GatlingPlugin)

// The arguments the stand-in recorder (src/main/java) received, compared with the expected ones, separated by spaces
val checkArgs = inputKey[Unit]("Checks the arguments the recorder received")

checkArgs := {
  val expected = complete.DefaultParsers.spaceDelimited("<args>").parsed.map(_.replace('_', ' ').replace("{base}", baseDirectory.value.getPath))
  val actual = IO.readLines(baseDirectory.value / "target" / "browser-recorder-args.txt")
  if (actual != expected) sys.error(s"Expected $expected, got $actual")
}
