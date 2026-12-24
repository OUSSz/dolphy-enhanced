package com.droid.dolphy

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.rememberSharedContentState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NamedNavArgument
import androidx.navigation.compose.composable

/**
 * Item 18 — predictive back + shared-element transitions.
 *
 * Predictive back itself needs two things, both wired up here and in
 * MainActivity:
 *  - `android:enableOnBackInvokedCallback="true"` in the manifest, and
 *  - Navigation Compose 2.8+, whose NavHost drives the pop enter/exit
 *    transitions from the back-gesture progress, so the swipe actually
 *    previews the previous screen instead of popping instantly.
 *
 * The shared-element part is the Functions-grid card morphing into the
 * screen it opens (the Material container transform), and back again when
 * the gesture is reversed. The two scopes a shared element needs are
 * carried through composition locals so no screen has to thread them:
 *  - [LocalSharedTransitionScope] is provided by the SharedTransitionLayout
 *    wrapping the screen NavHost in MainScaffold;
 *  - [LocalNavAnimatedVisibilityScope] is provided per destination by
 *    [functionDestination], which replaces the plain `composable` calls of
 *    that NavHost.
 *
 * A grid card and its destination share the key
 * `function-card:<route>` (see [functionCardSharedKey]). Only the card in
 * its section list carries the key — the pinned / favourites / recent
 * copies of the same card deliberately do not, so a key is never present
 * twice in one composition. A destination whose route has no grid card
 * (roots, argument routes, plugin screens) simply has no match and falls
 * back to the normal slide/fade transition.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedVisibilityScope =
    staticCompositionLocalOf<AnimatedContentScope?> { null }

/** Shared-element key shared by a Functions-grid card and its destination. */
fun functionCardSharedKey(route: String): String = "function-card:$route"

/**
 * Morphs this element into the destination with the same key (and back).
 * No-op when the element is not inside a shared-transition NavHost
 * destination, so it is safe to apply unconditionally.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.functionCardSharedBounds(route: String): Modifier {
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    val animatedVisibilityScope = LocalNavAnimatedVisibilityScope.current ?: return this
    return with(sharedTransitionScope) {
        sharedBounds(
            sharedContentState = rememberSharedContentState(key = functionCardSharedKey(route)),
            animatedVisibilityScope = animatedVisibilityScope,
            // No resizeMode: scaleToBounds is already the default for
            // sharedBounds. (ResizeMode.ScaleToBounds is a function, not a
            // value, so passing it bare does not compile.)
        )
    }
}

/**
 * Drop-in replacement for `NavGraphBuilder.composable` for the screen
 * NavHost. Besides registering the destination it:
 *  - exposes the destination's [AnimatedContentScope] through
 *    [LocalNavAnimatedVisibilityScope], and
 *  - wraps the destination content in a full-size box carrying the
 *    `function-card:<route>` shared element, so a Functions-grid card
 *    morphs into the screen it opens.
 *
 * Only `route` and `arguments` are forwarded: no destination in this
 * graph uses deep links or per-destination transitions (those live on the
 * NavHost itself).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun NavGraphBuilder.functionDestination(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable(route = route, arguments = arguments) { entry ->
        val animatedScope = this
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides animatedScope) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .functionCardSharedBounds(route),
            ) {
                with(animatedScope) { content(entry) }
            }
        }
    }
}
