package br.ora5maps.app.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.ui.theme.Ora5Theme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class NavHostTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tabsShowAndSwitch() {
        compose.setContent { Ora5Theme { Ora5NavHost() } }
        fun tab(label: String) = compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        listOf("Mapa", "Viagem", "Carro", "Ajustes").forEach { tab(it).assertExists() }
        tab("Carro").performClick()
        compose.onNodeWithText("Meu carro").assertExists()
        tab("Carro").assertIsSelected()
    }

    @Test fun wideWhenUnfolded() { assertTrue(isWide(700)); assertFalse(isWide(411)) }
}
