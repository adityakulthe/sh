package org.planx.sh.problem

import org.planx.sh.utility.Messaging
import org.planx.sh.solving.{Bindable, Binding, Calculator, Expression, ExpressionNil, FunExpression, Function, InstanceUnifier, State}

import scala.collection.mutable.{ListBuffer, Stack}

/** A single effect applied by 'execute', recorded so that 'undo' can replay it exactly. */
private[problem] sealed trait AppliedEffect
private[problem] case class AtomAdded(name: String, arguments: Array[Any]) extends AppliedEffect
private[problem] case class AtomDeleted(name: String, arguments: Array[Any]) extends AppliedEffect
private[problem] case class ValueUpdated(name: String, arguments: Array[Any], newValue: Any) extends AppliedEffect

/** Case class Operator represents an actual instance of an OperatorTemplate */
trait OperatorInstance

abstract class Operator() {
  var _name: String = ""
  var parameters: List[Term] = List()
  var precondition: Expression = ExpressionNil()
  var delete: List[Effect] = List()
  var add: List[Effect] = List()
  var assignment: List[Assignment] = List()
  var cost: Double = 0.0

  def apply(_args: List[Term]) = new Instance {
    var arguments = _args
    val blueprint = Bindable(parameters)
    val name = _name// + "(" + arguments.mkString(",") + ")"
  }

  protected trait Instance extends OperatorInstance with InstanceUnifier {
    /** The complete binding consists of the bindings for the parameter variables,
      * and the bindings for the precondition variables different than those in the parameters
      */
    //var complete_binding = Binding()

    override def decompose2(state: State) = precondition.getBindings(state, binding)

    override def decompose(state: State, domainTasks: List[Task], domainOperators: List[Operator]) = Iterator.empty

    override def toString = name + "(" + arguments.mkString(",") + ")"

    protected def instantiateEffectParams(bindable: Bindable, binding: Binding, state: State): Array[Any] = {
      val accumulator: Option[List[Any]] = Some(Nil)
      /** for every argument 'arg' in the blueprint 'bindable' find an appropriate binding 'value' */
      val result = bindable.arguments.foldLeft(accumulator)((acc, argument) => acc match {
        case Some(listOfValues) => argument match {
          /** Try to get names from binding. */
          case v: Var => binding.get(v) match {
            case Some(value) => Some(listOfValues :+ value)
            case None => None
          }
          /** If the name is a non-symbol, it is interpreted as a pre-filled argument. */
          case f: Function => Some(listOfValues :+ state.evaluate(f.name, f.args, binding))
          case value => Some(listOfValues :+ value)
        }
        /** Skip when extraction of the argument list fails. */
        case None => None
      })
      /** Expect that a valid argument list can be found in an operator. */
      result match {
        case Some(values) => values.toArray
        case None => throw new Exception(Messaging.printPlanningSystemComponentMessage("Operator") + ": Could not extract arguments for the " + name + " operator!")
      }
    }

    /** Evaluated effects of the operator by calling 'instantiateEffectParams' method.
      * The binding is the one that satisfied the precondition, which always extends the
      * parameter binding and is the only binding that can ground variables that the
      * precondition introduced.
      */
    def valuesToAdd(state: State, binding: Binding) = {
      add.flatMap {
        case a: Add => a.atom.arguments match {
          case args: List[Term] => List((a.atom.name, instantiateEffectParams(Bindable(args), binding, state)))
        }
        case f: ForallEffect => f.expr.getBindings(state, binding).flatMap(innerBinding => {
          f.predicates.map({
            case a: Add => (a.atom.name, instantiateEffectParams(Bindable(a.atom.arguments), innerBinding, state))
          })
        })
      }
    }

    def valuesToDelete(state: State, binding: Binding) = {
      delete.flatMap {
        case d: Delete => d.atom.arguments match {
          case args: List[Term] => List((d.atom.name, instantiateEffectParams(Bindable(args), binding, state)))
        }
        case f: ForallEffect => f.expr.getBindings(state, binding).flatMap(innerBinding => {
          f.predicates.map({
            case d: Delete => (d.atom.name, instantiateEffectParams(Bindable(d.atom.arguments), innerBinding, state))
          })
        })
      }
    }

    def valuesToUpdate(state: State, binding: Binding) = {
      assignment.flatMap {
        case na: NumericAssignment => {
          val (functionName, functionArgs, functionValue) = na.evaluate(binding, state)
          List((functionName, functionArgs, functionValue))
        }
      }
    }

    /** Effects recorded by the most recent 'execute' calls, in application order. */
    private val appliedEffects = new Stack[List[AppliedEffect]]

    /** 'execute' applies an operator to the state - it changes the state.
      * '_binding' must be a binding that satisfied the precondition (as produced by
      * 'decompose2'); grounding effects from the parameter binding alone loses the
      * variables the precondition introduced.
      */
    override def execute(state: State, _binding: Binding): Unit = {
      val effects = ListBuffer[AppliedEffect]()

      for ((predicateName, arguments) <- valuesToDelete(state, _binding) if state.contains(predicateName, arguments)) {
        state.remove(predicateName, arguments)    // valuesToDelete
        effects += AtomDeleted(predicateName, arguments)
      }
      for ((predicateName, arguments) <- valuesToAdd(state, _binding) if !state.contains(predicateName, arguments)) {
        state.add(predicateName, arguments) // valuesToAdd
        effects += AtomAdded(predicateName, arguments)
      }
      for ((functionName, arguments, value) <- valuesToUpdate(state, _binding)) {
        state.update(functionName, arguments, value) //valuesToUpdate
        effects += ValueUpdated(functionName, arguments, value)
      }

      appliedEffects.push(effects.toList)
    }

    /** Method 'undo' undoes an applied operator from the state - it returns the state as it was before applying this operator */
    override def undo(state: State): Unit = {
      if (appliedEffects.nonEmpty) {
        for (effect <- appliedEffects.pop().reverse) effect match {
          case AtomAdded(predicateName, arguments) => state.remove(predicateName, arguments) // valuesToAdd
          case AtomDeleted(predicateName, arguments) => state.add(predicateName, arguments) //valuesToDelete
          case ValueUpdated(functionName, arguments, newValue) =>
            state.update(functionName, arguments.dropRight(1) :+ newValue, arguments.last) // valuesToUpdate
        }
      }
    }
  }
}

trait Effect
trait Assignment extends Effect
case class Add(atom: Predicate) extends Effect
case class Delete(atom: Predicate) extends Effect
case class ForallEffect(expr: Expression, predicates: List[Effect], addList: Boolean = true) extends Effect

/**
  * Numeric effects use a selection of assignment operations in order to update the values of primitive numeric expressions.
  * The syntactic form of a numeric effect consists of an assignment operator (assign, increase, decrease, scale-up or scale-down),
  * one primitive numeric expression (lvalue), and a numeric expression (rvalue), which is an arithmetic expression whose terms and numbers are primitive numeric expressions.
  * For example, (increase p q) => p is lvalue, and (+ p q) is rvalue.
  * The assignment propositions would be as follows:
  * (assign p q)     => (= p q)
  * (increase p q)   => (= p (+ p q))
  * (decrease p q)   => (= p (- p q))
  * (scale-up p q)   => (= p (* p q))
  * (scale-down p q) => (= p (/ p q))
  * @param name - the name of the assignment operation
  * @param firstExpr - a primitive numeric expression, that is, a domain function
  * @param secondExpr - a number, a variable, or another primitive numeric expression
  */
case class NumericAssignment(name: String, firstExpr: FunExpression, secondExpr: FunExpression) extends Assignment {

  /** Evaluate the assignment without mutating shared operator data.
    * @return (function name, arguments including the previous value, new value)
    */
  def evaluate(binding: Binding, state: State): (String, Array[Any], Number) = {
    firstExpr match {
      case f: Function =>
        val operator = name match {
          case "assign" => ""
          case "increase" => "+"
          case "decrease" => "-"
          case "scale-up" => "*"
          case "scale-down" => "/"
          case other => throw new RuntimeException("Unsupported numeric assignment: " + other)
        }
        val (arguments, value) = helper(f, secondExpr, binding, operator, state)
        (f.name, arguments, value)
      case _ => throw new RuntimeException("The lvalue of a numeric assignment should be a primitive numeric expression, that is, a domain function.")
    }
  }

  protected def helper(f: Function, expr: FunExpression, binding: Binding, operator: String, state: State): (Array[Any], Number) = {
    val functionArgs = Bindable(f.args).apply(binding)
    val lv = f.evaluate(state, binding)
    val arguments: Array[Any] = (functionArgs :+ lv).toArray[Any]
    val value = expr match {
      case n: Number => if(operator.isEmpty) n else Calculator.calculate(operator, List(lv, n))
      case v: Var => val value = Bindable(v).apply(binding).head.asInstanceOf[Number]
        if(operator.isEmpty) value else Calculator.calculate(operator, List(lv, value))
      case ff: Function => val rv = ff.evaluate(state, binding)
        if(operator.isEmpty) rv else Calculator.calculate(operator, List(lv, rv))
    }
    (arguments, value)
  }
}
case class ObjectAssignment(arg1: FunExpression, arg2: Term) extends Effect with Assignment
case class EmptyEffect() extends Effect