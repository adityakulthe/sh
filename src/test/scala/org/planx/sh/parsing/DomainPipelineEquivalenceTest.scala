package org.planx.sh.parsing

import java.io.File
import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.problem.Domain
import scala.io.Source
import scala.util.Try

/**
 * Ingestion contract: a domain given as a string must produce exactly the same
 * `Domain` as the same bytes read from a file. Before this wave the string path
 * round-tripped through IR and ran the optimizer, which deleted every method of
 * every HDDL domain (undeclared type-guard atoms were treated as unsatisfiable)
 * while the file path used the native parser.
 */
class DomainPipelineEquivalenceTest extends AnyFunSuite {

  private val repositoryPath = "src/main/resources/repository"
  private val repository = new File(repositoryPath)

  private case class DomainFixture(directory: String, language: String, file: File)

  private def describe(directory: String): (String, String) = {
    if (directory.endsWith("-hddl")) ("HDDL", ".hddl")
    else if (directory.endsWith("-shop2")) ("SHOP2", ".shop2")
    else ("HPDL", ".hpdl")
  }

  private def fixtures: List[DomainFixture] = {
    val dirs = Option(repository.listFiles).getOrElse(Array.empty[File]).filter(_.isDirectory).sortBy(_.getName)
    dirs.toList.flatMap { dir =>
      val (language, extension) = describe(dir.getName)
      val baseName = dir.getName.stripSuffix("-hddl").stripSuffix("-shop2")
      val candidate = new File(dir, baseName + extension)
      if (candidate.isFile) Some(DomainFixture(dir.getName, language, candidate)) else None
    }
  }

  private def read(file: File): String = {
    val source = Source.fromFile(file)
    try source.mkString finally source.close()
  }

  private def signature(domain: Domain): (String, List[String], Set[String], Set[String]) = {
    val tasks = domain.tasks.map { task =>
      s"${task._name}|${task.parameters.mkString(",")}|${task.methods.size}"
    }
    val methods = domain.tasks.flatMap { task =>
      task.methods.map(method => s"${task._name}.${method.name}|${method.precondition}|${method.taskList}")
    }.toSet
    val operators = domain.operators.map { operator =>
      s"${operator._name}|${operator.parameters.mkString(",")}|${operator.precondition}|${operator.add}|${operator.delete}"
    }.toSet
    (domain.name, tasks, methods, operators)
  }

  private def parseBoth(fixture: DomainFixture) = {
    val parser = ParserFactory.getParser(fixture.language)
    val content = read(fixture.file)
    (Try(parser.parseDomainFromFile(fixture.file.getPath)), Try(parser.parseDomainFromString(content)))
  }

  test("repository exposes all 24 benchmark domains") {
    assert(fixtures.size == 24, s"expected 24 domains, found ${fixtures.map(_.directory)}")
  }

  fixtures.foreach { fixture =>
    test(s"string and file parsing agree on ${fixture.directory}") {
      val (fromFile, fromString) = parseBoth(fixture)

      (fromFile.isSuccess, fromString.isSuccess) match {
        case (true, true) =>
          assert(signature(fromString.get) == signature(fromFile.get),
            s"string and file parsers disagree for ${fixture.directory}")
        case (false, false) =>
          succeed
        case (fileResult, stringResult) =>
          fail(
            s"${fixture.directory}: file parsing ${outcome(fileResult)}, string parsing ${outcome(stringResult)}" +
              s" (file=${fromFile.failed.map(_.toString).getOrElse("ok")}, " +
              s"string=${fromString.failed.map(_.toString).getOrElse("ok")})")
      }
    }
  }

  test("string parsing of a valid HPDL domain does not throw") {
    List("dwr", "rover").foreach { domainName =>
      val (language, extension) = describe(domainName)
      val file = new File(s"$repositoryPath/$domainName/${domainName.stripSuffix("-hddl").stripSuffix("-shop2")}$extension")
      val parser = ParserFactory.getParser(language)
      val result = Try(parser.parseDomainFromString(read(file)))
      assert(result.isSuccess, s"$domainName: ${result.failed.map(_.toString).getOrElse("")}")
    }
  }

  private def outcome(success: Boolean): String = if (success) "succeeded" else "failed"
}
