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

import java.io.{ File, InputStream, OutputStream }
import java.util.concurrent.TimeUnit

import scala.concurrent.duration._
import scala.jdk.CollectionConverters._
import scala.util.Try

/**
 * Runs a process until it exits, and copies its output to ''out'' and ''err''. Unlike sbt's `Fork`, it lets the process stop gracefully when sbt cancels the
 * task (Ctrl+C in the sbt shell) or exits (Ctrl+C in batch mode), and keeps copying its output meanwhile, e.g. the report of a recorder's shutdown hook.
 */
private[gatling] object ForkedProcess {

  /**
   * The longest wait for the process to stop after a cancellation. The process is killed after it.
   */
  val DefaultStopTimeout: FiniteDuration = 60.seconds

  // The longest wait for the last output of the process after it exits.
  private val OutputTimeoutMillis = 5000L

  /**
   * Runs ''command'' and returns its exit code. When the calling thread is interrupted, sends SIGTERM to the process (SIGINT and SIGTERM both run a JVM's
   * shutdown hooks), waits for it to stop at most ''stopTimeout'', then throws the [[InterruptedException]].
   */
  def run(
      command: Seq[String],
      environment: Map[String, String],
      workingDirectory: File,
      out: OutputStream,
      err: OutputStream,
      stopTimeout: FiniteDuration = DefaultStopTimeout
  ): Int = {
    // The process reads sbt's standard input: gatling-browser's recorder stops on Enter
    val builder = new ProcessBuilder(command.asJava).directory(workingDirectory).redirectInput(ProcessBuilder.Redirect.INHERIT)
    builder.environment().putAll(environment.asJava)
    val process = builder.start()
    val copies = List(copy(process.getInputStream, out), copy(process.getErrorStream, err))

    // Ctrl+C in batch mode can stop sbt's JVM: its shutdown waits for the process, so that the process's last output still shows
    val shutdownHook = new Thread(() => stop(process, copies, stopTimeout), "gatling-forked-process-stop")
    Runtime.getRuntime.addShutdownHook(shutdownHook)
    try {
      val exitCode = process.waitFor()
      copies.foreach(_.join(OutputTimeoutMillis))
      exitCode
    } catch {
      case e: InterruptedException =>
        stop(process, copies, stopTimeout)
        throw e
    } finally {
      // Fails when the JVM is already shutting down
      Try(Runtime.getRuntime.removeShutdownHook(shutdownHook))
    }
  }

  private def stop(process: Process, copies: Seq[Thread], timeout: FiniteDuration): Unit = {
    // Process.destroy() also closes the streams of the process, which then misses its last output
    process.toHandle.destroy()
    val stopped =
      try process.waitFor(timeout.toMillis, TimeUnit.MILLISECONDS)
      catch { case _: InterruptedException => false }
    if (!stopped) {
      process.destroyForcibly()
    }
    Try(copies.foreach(_.join(OutputTimeoutMillis)))
  }

  private def copy(in: InputStream, out: OutputStream): Thread = {
    val copying: Runnable = () => {
      // Fails when the process is killed: its output is lost anyway
      Try {
        val buffer = new Array[Byte](8192)
        var read = in.read(buffer)
        while (read != -1) {
          out.write(buffer, 0, read)
          out.flush()
          read = in.read(buffer)
        }
      }
      ()
    }
    val thread = new Thread(copying, "gatling-forked-process-output")
    thread.setDaemon(true)
    thread.start()
    thread
  }
}
