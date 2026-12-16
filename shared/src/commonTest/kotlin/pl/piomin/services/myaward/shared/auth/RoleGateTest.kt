package pl.piomin.services.myaward.shared.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

class RoleGateTest {
    @Test
    fun `shopper gate admits a shopper token`() {
        val decision = RoleGate(Role.SHOPPER).evaluate(jwtWithRoles("shopper"))

        assertEquals(GateDecision.Allowed(setOf(Role.SHOPPER)), decision)
    }

    @Test
    fun `customer gate admits a customer token`() {
        val decision = RoleGate(Role.CUSTOMER).evaluate(jwtWithRoles("customer"))

        assertEquals(GateDecision.Allowed(setOf(Role.CUSTOMER)), decision)
    }

    @Test
    fun `customer gate refuses a shopper token`() {
        val decision = RoleGate(Role.CUSTOMER).evaluate(jwtWithRoles("shopper"))

        assertEquals(GateDecision.WrongRole(Role.CUSTOMER, setOf(Role.SHOPPER)), decision)
    }

    @Test
    fun `shopper gate refuses a customer token`() {
        val decision = RoleGate(Role.SHOPPER).evaluate(jwtWithRoles("customer"))

        assertEquals(GateDecision.WrongRole(Role.SHOPPER, setOf(Role.CUSTOMER)), decision)
    }

    @Test
    fun `a token with no roles is refused with an empty actual set`() {
        val decision = RoleGate(Role.SHOPPER).evaluate(unsignedJwt("""{"sub":"s"}"""))

        assertEquals(GateDecision.WrongRole(Role.SHOPPER, emptySet()), decision)
    }

    @Test
    fun `a token with only unknown roles is refused`() {
        val decision = RoleGate(Role.SHOPPER).evaluate(jwtWithRoles("superuser"))

        assertEquals(GateDecision.WrongRole(Role.SHOPPER, emptySet()), decision)
    }

    @Test
    fun `an unreadable token is Unreadable and never Allowed`() {
        val decision = RoleGate(Role.SHOPPER).evaluate("not-a-token")

        assertIs<GateDecision.Unreadable>(decision)
        assertNotEquals<GateDecision>(GateDecision.Allowed(emptySet()), decision)
    }

    @Test
    fun `a token carrying both customer and shopper admits either gate`() {
        val token = jwtWithRoles("customer", "shopper")
        val both = setOf(Role.CUSTOMER, Role.SHOPPER)

        assertEquals(GateDecision.Allowed(both), RoleGate(Role.SHOPPER).evaluate(token))
        assertEquals(GateDecision.Allowed(both), RoleGate(Role.CUSTOMER).evaluate(token))
    }

    @Test
    fun `an admin token does not pass the shopper gate`() {
        val decision = RoleGate(Role.SHOPPER).evaluate(jwtWithRoles("admin"))

        assertEquals(GateDecision.WrongRole(Role.SHOPPER, setOf(Role.ADMIN)), decision)
    }
}
