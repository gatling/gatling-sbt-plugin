/*
 * Copyright 2011-2026 GatlingCorp (https://gatling.io)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.gatling.sbt.utils

import java.io.{ ByteArrayOutputStream, File }
import java.nio.charset.StandardCharsets.UTF_8
import java.util.concurrent.atomic.AtomicReference

import scala.concurrent.duration._

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

// The processes are shell scripts: these tests run on Linux and macOS only, like the CI.
class ForkedProcessSpec extends AnyFlatSpec with Matchers {
  private val workingDirectory = new File(".").getAbsoluteFile

  private def run(script: String, stopTimeout: FiniteDuration = ForkedProcess.DefaultStopTimeout): (Int, String, String) = {
    val out = new ByteArrayOutputStream
    val err = new ByteArrayOutputStream
    val exitCode = ForkedProcess.run(List("sh", "-c", script), Map("GREETING" -> "hello"), workingDirectory, out, err, stopTimeout)
    (exitCode, out.toString(UTF_8.name), err.toString(UTF_8.name))
  }

  "run" should "return the exit code and copy the output" in {
    run("""echo "$GREETING"; echo oops >&2; exit 3""") shouldBe ((3, "hello\n", "oops\n"))
  }

  // A thread that runs the script, interrupted when the script is ready
  private def interrupted(script: String, stopTimeout: FiniteDuration): (Throwable, String) = {
    val out = new ByteArrayOutputStream
    val failure = new AtomicReference[Throwable]
    val running: Runnable = () =>
      try {
        ForkedProcess.run(List("sh", "-c", script), Map.empty, workingDirectory, out, new ByteArrayOutputStream, stopTimeout)
        ()
      } catch { case e: Throwable => failure.set(e) }
    val thread = new Thread(running)
    thread.start()
    val deadline = 10.seconds.fromNow
    while (!out.toString(UTF_8.name).contains("ready") && deadline.hasTimeLeft()) Thread.sleep(50)
    thread.interrupt()
    thread.join(30.seconds.toMillis)
    thread.isAlive shouldBe false
    (failure.get, out.toString(UTF_8.name))
  }

  it should "stop the process gracefully when interrupted, and copy its last output" in {
    val (failure, output) = interrupted("""trap 'sleep 1; echo report; exit 143' TERM; echo ready; while true; do sleep 0.1; done""", 30.seconds)
    failure shouldBe an[InterruptedException]
    output shouldBe "ready\nreport\n"
  }

  it should "kill the process when it doesn't stop in time" in {
    val start = System.nanoTime()
    val (failure, output) = interrupted("""trap '' TERM; echo ready; while true; do sleep 0.1; done""", 1.second)
    failure shouldBe an[InterruptedException]
    output shouldBe "ready\n"
    (System.nanoTime() - start).nanos should be < 20.seconds
  }
}
