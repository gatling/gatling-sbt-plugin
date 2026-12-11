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

import java.io.{ File, FileOutputStream }
import java.nio.file.Files
import java.util.zip.{ ZipEntry, ZipOutputStream }

import io.gatling.sbt.utils.StartBrowserRecorderUtils._

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import sbt.complete.DefaultParsers.completions
import sbt.complete.Parser

class StartBrowserRecorderUtilsSpec extends AnyFlatSpec with Matchers {
  private def parsed(input: String): Either[String, Seq[String]] = Parser.parse(input, argumentsParser)

  "argumentsParser" should "accept that no args are specified" in {
    parsed("") shouldBe Right(Nil)
  }

  it should "pass the arguments as typed" in {
    parsed(" --url https://shop.example.com/?q=1 --name Shop --headless") shouldBe Right(
      List("--url", "https://shop.example.com/?q=1", "--name", "Shop", "--headless")
    )
  }

  it should "accept options it doesn't know" in {
    parsed(" --future-option 42") shouldBe Right(List("--future-option", "42"))
  }

  it should "unquote quoted arguments" in {
    parsed(""" --mask "Order #123" --name Shop""") shouldBe Right(List("--mask", "Order #123", "--name", "Shop"))
  }

  // The display of a completion is the whole option: compare only what it appends
  private def completed(input: String): Set[String] = completions(argumentsParser, input, 1).get.map(_.append)

  it should "complete the recorder's options" in {
    completed(" --") shouldBe browserRecorderOpts.map(_.stripPrefix("--"))
    completed(" --rep") shouldBe Set("air")
    completed(" --url https://shop.example.com --na") shouldBe Set("me")
  }

  "withProject" should "add the project directory when not specified" in {
    withProject(List("--url", "https://shop.example.com", "--name", "Shop"), new File("/work/shop")) shouldBe List(
      "--url",
      "https://shop.example.com",
      "--name",
      "Shop",
      "--project",
      new File("/work/shop").getPath
    )
  }

  it should "not override the project directory the user specified" in {
    withProject(List("--project", "/elsewhere", "--list-steps"), new File("/work/shop")) shouldBe List("--project", "/elsewhere", "--list-steps")
  }

  private def withTempDir[T](f: File => T): T = {
    val dir = Files.createTempDirectory("browser-recorder-classpath").toFile
    try f(dir)
    finally sbt.IO.delete(dir)
  }

  private def jar(file: File, entries: String*): File = {
    val zip = new ZipOutputStream(new FileOutputStream(file))
    try
      entries.foreach { entry =>
        zip.putNextEntry(new ZipEntry(entry))
        zip.closeEntry()
      }
    finally zip.close()
    file
  }

  private val RecorderClassFile = "io/gatling/browser/recorder/BrowserRecorder.class"

  "isRecorderOnClasspath" should "find the recorder in a jar" in withTempDir { dir =>
    val other = jar(new File(dir, "other.jar"), "io/gatling/Other.class")
    val browser = jar(new File(dir, "gatling-browser.jar"), RecorderClassFile)
    isRecorderOnClasspath(List(other, browser)) shouldBe true
  }

  it should "find the recorder in a directory" in withTempDir { dir =>
    val classFile = new File(dir, RecorderClassFile)
    classFile.getParentFile.mkdirs()
    classFile.createNewFile()
    isRecorderOnClasspath(List(dir)) shouldBe true
  }

  it should "not find the recorder when no classpath element has it" in withTempDir { dir =>
    val other = jar(new File(dir, "other.jar"), "io/gatling/Other.class")
    val notAJar = new File(dir, "notAJar.jar")
    Files.write(notAJar.toPath, "not a jar".getBytes)
    isRecorderOnClasspath(List(other, notAJar, new File(dir, "missing.jar"), new File(dir, "missing-dir"))) shouldBe false
  }

  "missingRecorderMessage" should "tell which dependency to add, in which configuration" in {
    missingRecorderMessage("test") should include(""""io.gatling" % "gatling-browser" % "<version>" % "test"""")
  }
}
