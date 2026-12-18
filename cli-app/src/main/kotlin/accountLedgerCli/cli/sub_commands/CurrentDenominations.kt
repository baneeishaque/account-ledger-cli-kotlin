package accountLedgerCli.cli.sub_commands

import account.ledger.library.api.response.AccountDenominationsResponse
import account.ledger.library.enums.EnvironmentFileEntryEnum
import account.ledger.library.operations.ServerOperations
import accountLedgerCli.enums.CommandLineApiMethodCurrentDenominationsArgumentsEnum
import accountLedgerCli.enums.CommandLineApiMethodsEnum
import common.utils.library.cli.sub_commands.SubCommandEnhancedWithUserIdAsArgument
import common.utils.library.utils.ApiUtilsInteractiveCommon
import io.github.cdimascio.dotenv.Dotenv
import kotlinx.cli.ArgType
import kotlinx.cli.optional
import java.util.Locale

class CurrentDenominations(

    override val isDevelopmentMode: Boolean = false,
    override val dotEnv: Dotenv

) : SubCommandEnhancedWithUserIdAsArgument(

    name = CommandLineApiMethodsEnum.CurrentDenominations.name,
    actionDescription = "Get current denominations of a wallet account",
    isDevelopmentMode = isDevelopmentMode,
    dotEnv = dotEnv
) {

    private val accountIdDescription: String = "ID of the wallet account"
    private var accountId: Int? by argument(

        type = ArgType.Int,
        fullName = CommandLineApiMethodCurrentDenominationsArgumentsEnum.AccountId.name,
        description = accountIdDescription

    ).optional()

    override fun beforeExecuteActions() {}

    override fun furtherActions(userIdLocal: Int) {

        val resolvedAccountId = resolveAccountId() ?: return
        val responseResult = ServerOperations.getAccountDenominations(
            userId = userIdLocal.toUInt(),
            accountId = resolvedAccountId.toUInt(),
            isConsoleMode = true,
            isDevelopmentMode = isDevelopmentMode
        )

        if (responseResult.isFailure) {

            ApiUtilsInteractiveCommon.printErrorMessageForApi(
                errorMessage = responseResult.exceptionOrNull()?.message ?: "Unknown API error"
            )
            return
        }

        val response = responseResult.getOrNull()

        if (response == null) {

            printMalformedResponseError()
            return
        }

        if (response.status != 0u) {

            ApiUtilsInteractiveCommon.printErrorMessageForApi(
                errorMessage = response.error ?: "Unknown API error"
            )
            return
        }

        printBreakdown(response)
    }

    private fun resolveAccountId(): Int? {

        val requestedAccountId = accountId

        if (requestedAccountId != null) {

            if (requestedAccountId <= 0) {

                ApiUtilsInteractiveCommon.printNegativeNumberOrZeroArgumentValueMessageForApi(
                    argumentSummary = accountIdDescription
                )
                return null
            }

            return requestedAccountId
        }

        val environmentAccountId = dotEnv[EnvironmentFileEntryEnum.WALLET_ACCOUNT_ID.name]

        if (environmentAccountId.isNullOrEmpty()) {

            ApiUtilsInteractiveCommon.printMissingArgumentMessageForApi(argumentSummary = accountIdDescription)
            return null
        }

        return try {

            val parsedAccountId = environmentAccountId.toInt()

            if (parsedAccountId <= 0) {

                ApiUtilsInteractiveCommon.printNegativeNumberOrZeroArgumentValueMessageForApi(
                    argumentSummary = accountIdDescription
                )
                null
            } else {

                parsedAccountId
            }
        } catch (_: NumberFormatException) {

            ApiUtilsInteractiveCommon.printInvalidArgumentValueMessageForApi(argumentSummary = accountIdDescription)
            null
        }
    }

    private fun printBreakdown(response: AccountDenominationsResponse) {

        val counts = response.counts
        val totalPaise = response.totalPaise
        val transactionCount = response.transactionCount
        val classifiedCount = response.classifiedTransactionCount
        val partialCount = response.partialDenominationTransactionCount
        val unclassifiedCount = response.unclassifiedTransactionCount
        val unclassifiedNetPaise = response.unclassifiedNetPaise
        val ledgerNetPaise = response.ledgerNetPaise

        if (counts == null || response.accountId == null || totalPaise == null || transactionCount == null || classifiedCount == null ||
            partialCount == null || unclassifiedCount == null || unclassifiedNetPaise == null || ledgerNetPaise == null
        ) {

            printMalformedResponseError()
            return
        }

        val rows = listOf(
            DenominationRow("₹500 note", 50000L, counts.notes500),
            DenominationRow("₹200 note", 20000L, counts.notes200),
            DenominationRow("₹100 note", 10000L, counts.notes100),
            DenominationRow("₹50 note", 5000L, counts.notes50),
            DenominationRow("₹20 note", 2000L, counts.notes20),
            DenominationRow("₹10 note", 1000L, counts.notes10),
            DenominationRow("₹5 note", 500L, counts.notes5),
            DenominationRow("₹2 note", 200L, counts.notes2),
            DenominationRow("₹1 note", 100L, counts.notes1),
            DenominationRow("₹20 coin", 2000L, counts.coins20),
            DenominationRow("₹10 coin", 1000L, counts.coins10),
            DenominationRow("₹5 coin", 500L, counts.coins5),
            DenominationRow("₹2 coin", 200L, counts.coins2),
            DenominationRow("₹1 coin", 100L, counts.coins1),
            DenominationRow("₹0.50 coin", 50L, counts.coins05)
        )

        if (rows.any { it.count == null }) {

            printMalformedResponseError()
            return
        }

        val resolvedRows = rows.map { DenominationRow(it.label, it.paiseValue, it.count!!) }
        var hasNegativeCount = false

        for (row in resolvedRows) {

            if (row.count!! < 0) {

                hasNegativeCount = true
            }

            val subtotalPaise = row.count!! * row.paiseValue
            println("${row.label} x ${row.count} = ${formatPaise(subtotalPaise)}")
        }

        println("Total: ${formatPaise(totalPaise)}")
        println("Transactions: $transactionCount (classified: $classifiedCount, partial: $partialCount, unclassified: $unclassifiedCount)")
        println("Unclassified net: ${formatPaise(unclassifiedNetPaise)}")
        println("Ledger net: ${formatPaise(ledgerNetPaise)}")

        if (unclassifiedCount > 0 || partialCount > 0) {

            println("Warning: $unclassifiedCount unclassified and $partialCount partial transactions; unclassified net ${formatPaise(unclassifiedNetPaise)}")
        }

        if (ledgerNetPaise != totalPaise) {

            println("Warning: ledger net ${formatPaise(ledgerNetPaise)} does not match denomination total ${formatPaise(totalPaise)}")
        }

        if (hasNegativeCount) {

            println("Warning: one or more denomination counts are negative")
        }
    }

    private fun printMalformedResponseError() {

        ApiUtilsInteractiveCommon.printErrorMessageForApi(errorMessage = "Malformed API response")
    }

    private fun formatPaise(paise: Long): String {

        val absolutePaise = if (paise < 0) -paise else paise
        val sign = if (paise < 0) "-" else ""
        return sign + "₹" + String.format(Locale.US, "%,d.%02d", absolutePaise / 100, absolutePaise % 100)
    }

    private data class DenominationRow(val label: String, val paiseValue: Long, val count: Long?)
}
