package dev.alinanova.tidalwatch.core.repo

/**
 * One thing every implementation of a repository must do. [run] is given a new, empty repository
 * and throws if it does not do it. No test framework is used, so that any test can run the cases.
 */
class ContractCase<R>(val name: String, val run: suspend (R) -> Unit)
