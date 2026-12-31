package io.github.hoford.siegeweave.net

import io.github.hoford.siegeweave.sim.Activate
import io.github.hoford.siegeweave.sim.Build
import io.github.hoford.siegeweave.sim.Deploy
import io.github.hoford.siegeweave.sim.Move
import io.github.hoford.siegeweave.sim.Power
import io.github.hoford.siegeweave.sim.Recycle
import io.github.hoford.siegeweave.sim.SetProduction
import io.github.hoford.siegeweave.sim.SwitchBridges
import io.github.hoford.siegeweave.sim.Tether
import io.github.hoford.siegeweave.sim.Upgrade
import kotlin.test.Test
import kotlin.test.assertEquals

class ProtocolTest {
    @Test
    fun everyMessageSurvivesTheTrip() {
        val commands =
            listOf(
                Move(1, -100, 37),
                Build(0, 7, 47, 29),
                Upgrade(0, 70_000),
                Recycle(1, 3),
                Tether(2),
                SetProduction(0, 12, 5),
                Deploy(1, listOf(300, 0, 0, 12, 0, 1)),
                SwitchBridges(1),
                Activate(3, Power.EMP),
            )
        for (m in listOf(
            Message.Lobby(3, "hard", true),
            Message.Start(-5, 7, "easy", false),
            Message.Cmd(900, commands),
            Message.TickDone(901),
            Message.Hash(1, 930, 0x1234_5678_9ABCL),
        )) {
            assertEquals(m, Protocol.decode(Protocol.encode(m)))
        }
    }
}
