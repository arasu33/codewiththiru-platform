package com.codewiththiru.platform.game.reward.testing

import com.codewiththiru.platform.game.reward.api.RewardBalance
import com.codewiththiru.platform.game.reward.api.RewardDefinition
import com.codewiththiru.platform.game.reward.api.RewardType
import com.codewiththiru.platform.game.reward.manager.RewardManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeRewardManager : RewardManager {
    private val balances = mutableMapOf<RewardType, Long>()
    private val balanceFlows = mutableMapOf<RewardType, MutableStateFlow<RewardBalance>>()
    private val inventory = mutableSetOf<String>()
    private val processedIdempotencyKeys = mutableSetOf<String>()

    override suspend fun grantReward(
        reward: RewardDefinition,
        idempotencyKey: String,
    ): Boolean {
        if (!processedIdempotencyKeys.add(idempotencyKey)) {
            return false
        }
        val updatedAmount = (balances[reward.type] ?: 0L) + reward.amount
        balances[reward.type] = updatedAmount

        val newBalance = RewardBalance(reward.type, updatedAmount)
        val flow = balanceFlows.getOrPut(reward.type) { MutableStateFlow(newBalance) }
        flow.value = newBalance
        return true
    }

    override suspend fun getBalance(type: RewardType): RewardBalance = RewardBalance(type, balances[type] ?: 0L)

    override fun observeBalance(type: RewardType): StateFlow<RewardBalance> =
        balanceFlows
            .getOrPut(type) { MutableStateFlow(RewardBalance(type, balances[type] ?: 0L)) }
            .asStateFlow()

    override suspend fun hasInventoryItem(itemId: String): Boolean = inventory.contains(itemId)

    fun addItemToInventory(itemId: String) {
        inventory.add(itemId)
    }
}
