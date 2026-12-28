package io.github.danix29.irontier.presentation

import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.tier.RankMemory
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.body.BodyRoute
import io.github.danix29.irontier.presentation.checkin.CheckInRoute
import io.github.danix29.irontier.presentation.checkin.CheckInsRoute
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.ScreenPadding
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.exercises.CustomExercisesRoute
import io.github.danix29.irontier.presentation.exercises.ExerciseEditorRoute
import io.github.danix29.irontier.presentation.gym.GymRoute
import io.github.danix29.irontier.presentation.marks.MarksRoute
import io.github.danix29.irontier.presentation.motion.LocalLight
import io.github.danix29.irontier.presentation.motion.Stage
import io.github.danix29.irontier.presentation.nav.AddFriendDestination
import io.github.danix29.irontier.presentation.nav.BodyDestination
import io.github.danix29.irontier.presentation.nav.CheckInDestination
import io.github.danix29.irontier.presentation.nav.CheckInsDestination
import io.github.danix29.irontier.presentation.nav.CircleDestination
import io.github.danix29.irontier.presentation.nav.CustomExercisesDestination
import io.github.danix29.irontier.presentation.nav.ExerciseEditorDestination
import io.github.danix29.irontier.presentation.nav.FoodDestination
import io.github.danix29.irontier.presentation.nav.FriendDestination
import io.github.danix29.irontier.presentation.nav.GymDestination
import io.github.danix29.irontier.presentation.nav.MarksDestination
import io.github.danix29.irontier.presentation.nav.NutritionDestination
import io.github.danix29.irontier.presentation.nav.OnlineDestination
import io.github.danix29.irontier.presentation.nav.PlanCodec
import io.github.danix29.irontier.presentation.nav.ProfileDestination
import io.github.danix29.irontier.presentation.nav.RecipesDestination
import io.github.danix29.irontier.presentation.nav.RoomDestination
import io.github.danix29.irontier.presentation.nav.RoutineDestination
import io.github.danix29.irontier.presentation.nav.RoutineEditorDestination
import io.github.danix29.irontier.presentation.nav.SessionDestination
import io.github.danix29.irontier.presentation.nav.SettingsDestination
import io.github.danix29.irontier.presentation.nav.ShareAppDestination
import io.github.danix29.irontier.presentation.nav.TrainDestination
import io.github.danix29.irontier.presentation.nutrition.AddFoodRoute
import io.github.danix29.irontier.presentation.nutrition.NutritionNavigation
import io.github.danix29.irontier.presentation.nutrition.NutritionRoute
import io.github.danix29.irontier.presentation.nutrition.RecipesRoute
import io.github.danix29.irontier.presentation.profile.ProfileRoute
import io.github.danix29.irontier.presentation.routines.RoutineEditorRoute
import io.github.danix29.irontier.presentation.session.SessionRoute
import io.github.danix29.irontier.presentation.settings.SettingsNavigation
import io.github.danix29.irontier.presentation.settings.SettingsRoute
import io.github.danix29.irontier.presentation.settings.ShareAppScreen
import io.github.danix29.irontier.presentation.social.AddFriendRoute
import io.github.danix29.irontier.presentation.social.CircleNavigation
import io.github.danix29.irontier.presentation.social.CircleRoute
import io.github.danix29.irontier.presentation.social.FriendRoute
import io.github.danix29.irontier.presentation.social.OnlineRoute
import io.github.danix29.irontier.presentation.social.RoomAlerts
import io.github.danix29.irontier.presentation.social.RoomRoute
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import io.github.danix29.irontier.presentation.train.TrainActions
import io.github.danix29.irontier.presentation.train.TrainRoute
import io.github.danix29.irontier.presentation.update.Updates
import io.github.danix29.irontier.presentation.workout.RoutineRoute
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface AppState {
    data object Loading : AppState

    /** First run: nothing works without a profile. */
    data object NeedsProfile : AppState

    /** @property session title of the session in progress, if any. */
    data class Ready(val session: String?) : AppState
}

@HiltViewModel
class AppViewModel @Inject constructor(profiles: ProfileRepository, workouts: WorkoutRepository, ranks: RankMemory) : ViewModel() {
    /** The last known global tier: the rock behind the app has its color. */
    val tier: StateFlow<Tier> = ranks.ranks.map { it?.global ?: Tier.UNRANKED }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Tier.UNRANKED)

    val state: StateFlow<AppState> = combine(profiles.profile, workouts.activeSession) { profile, session ->
        if (profile == null) AppState.NeedsProfile else AppState.Ready(session?.title)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppState.Loading)
}

@Composable
fun IronTierApp(modifier: Modifier = Modifier, viewModel: AppViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tier by viewModel.tier.collectAsStateWithLifecycle()
    var asksMarks by rememberSaveable { mutableStateOf(false) }
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Stage(if (tier == Tier.UNRANKED) IronColors.ChalkMuted else tier.color, Modifier.fillMaxSize()) {
            when (val current = state) {
                AppState.Loading -> Unit
                AppState.NeedsProfile -> ProfileRoute(onBack = null, onSaved = { asksMarks = true })
                is AppState.Ready ->
                    if (asksMarks) MarksRoute(onBack = null, onContinue = { asksMarks = false }) else MainNavigation(current.session)
            }
        }
    }
}

private enum class Tab(val destination: Any, @param:StringRes val label: Int, val icon: ImageVector) {
    BODY(BodyDestination, R.string.nav_body, IronIcons.Body),
    TRAIN(TrainDestination, R.string.nav_train, IronIcons.Train),
    CIRCLE(CircleDestination, R.string.nav_circle, IronIcons.Circle),
    NUTRITION(NutritionDestination, R.string.nav_nutrition, IronIcons.Nutrition),
    SETTINGS(SettingsDestination, R.string.nav_settings, IronIcons.Settings),
}

@Composable
private fun MainNavigation(session: String?) {
    val controller = rememberNavController()
    val entry by controller.currentBackStackEntryAsState()
    val currentTab = entry?.tab
    val light = LocalLight.current

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AppNavHost(controller, hasSession = session != null, Modifier.weight(1f))
            // Outside the tabs there may be something half written.
            Updates(isIdle = session == null && currentTab != null)
            if (currentTab != null) {
                if (session != null) SessionBanner(session, { controller.navigate(SessionDestination) { launchSingleTop = true } })
                TabBar(currentTab) {
                    // Otherwise the light would stay under the bar, where it has just been called.
                    light.moveTo((it.ordinal + 0.5f) / Tab.entries.size, TAB_LIGHT)
                    controller.openTab(it.destination)
                }
            }
        }
        RoomAlerts(Modifier.align(Alignment.TopCenter))
    }
}

private val NavBackStackEntry.tab: Tab? get() = Tab.entries.firstOrNull { destination.hasRoute(it.destination::class) }

/** Where a tab is in the bar is where it comes from; any other screen appears in its place. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.towards(): SlideDirection? {
    val from = initialState.tab ?: return null
    val to = targetState.tab ?: return null
    return if (to > from) SlideDirection.Start else SlideDirection.End
}

private fun NavHostController.openTab(destination: Any) = navigate(destination) {
    popUpTo<BodyDestination> { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun AppNavHost(controller: NavHostController, hasSession: Boolean, modifier: Modifier) {
    val back: () -> Unit = { controller.popBackStack() }
    val currentHasSession by rememberUpdatedState(hasSession)
    // With a session open there is nothing to check in: every start leads back to it.
    val start: (String, List<RoutineExercise>) -> Unit = { title, exercises ->
        val destination: Any = if (currentHasSession) SessionDestination else CheckInDestination(title, PlanCodec.encode(exercises))
        controller.navigate(destination) { launchSingleTop = true }
    }
    NavHost(
        controller,
        startDestination = BodyDestination,
        modifier = modifier,
        enterTransition = {
            val fade = fadeIn(tween(TRANSITION_MILLIS))
            towards()?.let { fade + slideIntoContainer(it, tween(SLIDE_MILLIS, easing = EaseOutCubic)) { width -> width / SLIDE_PART } } ?: fade
        },
        exitTransition = {
            val fade = fadeOut(tween(TRANSITION_MILLIS))
            towards()?.let { fade + slideOutOfContainer(it, tween(SLIDE_MILLIS, easing = EaseOutCubic)) { width -> width / SLIDE_PART } } ?: fade
        },
    ) {
        composable<BodyDestination> { BodyRoute() }
        composable<TrainDestination> {
            TrainRoute(
                remember(controller, start) {
                    TrainActions(
                        start = start,
                        openRoutine = { controller.navigate(RoutineDestination(it)) },
                        edit = { controller.navigate(RoutineEditorDestination(it)) },
                    )
                },
            )
        }
        composable<NutritionDestination> {
            NutritionRoute(
                remember(controller) {
                    NutritionNavigation(
                        profile = { controller.navigate(ProfileDestination) },
                        addFood = { date, slot -> controller.navigate(FoodDestination(date.toEpochDay(), slot.name)) },
                        recipes = { date, slot -> controller.navigate(RecipesDestination(date.toEpochDay(), slot.name)) },
                    )
                },
            )
        }
        composable<FoodDestination> { entry ->
            val destination = entry.toRoute<FoodDestination>()
            AddFoodRoute({ controller.navigate(RecipesDestination(destination.epochDay, destination.slot)) }, back)
        }
        composable<RecipesDestination> { RecipesRoute(back) }
        composable<SettingsDestination> {
            SettingsRoute(
                remember(controller) {
                    SettingsNavigation(
                        marks = { controller.navigate(MarksDestination) },
                        gym = { controller.navigate(GymDestination) },
                        shareApp = { controller.navigate(ShareAppDestination) },
                        profile = { controller.navigate(ProfileDestination) },
                        customExercises = { controller.navigate(CustomExercisesDestination) },
                        checkIns = { controller.navigate(CheckInsDestination) },
                        online = { controller.navigate(OnlineDestination) },
                    )
                },
            )
        }
        composable<CheckInDestination> {
            CheckInRoute(
                onBack = back,
                onStarted = {
                    controller.navigate(SessionDestination) { popUpTo<CheckInDestination> { inclusive = true } }
                },
            )
        }
        composable<SessionDestination> {
            SessionRoute(
                onBack = back,
                onEnded = { controller.popBackStack<BodyDestination>(inclusive = false) },
                onCreateExercise = { controller.navigate(ExerciseEditorDestination()) },
                onOpenRoom = { controller.navigate(RoomDestination) { launchSingleTop = true } },
            )
        }
        composable<RoutineDestination> { RoutineRoute(it.toRoute<RoutineDestination>().routineId, start, back) }
        composable<RoutineEditorDestination> {
            RoutineEditorRoute(back, { controller.navigate(ExerciseEditorDestination()) })
        }
        composable<ExerciseEditorDestination> { ExerciseEditorRoute(back) }
        composable<CustomExercisesDestination> {
            CustomExercisesRoute({ controller.navigate(ExerciseEditorDestination(it)) }, back)
        }
        composable<ProfileDestination> { ProfileRoute(back) }
        composable<MarksDestination> { MarksRoute(back) }
        composable<ShareAppDestination> { ShareAppScreen(back) }
        composable<GymDestination> { GymRoute(back) }
        composable<CheckInsDestination> { CheckInsRoute(back) }
        composable<CircleDestination> {
            CircleRoute(
                remember(controller) {
                    CircleNavigation(
                        friend = { controller.navigate(FriendDestination(it)) },
                        addFriend = { controller.navigate(AddFriendDestination) },
                        room = { controller.navigate(RoomDestination) },
                    )
                },
            )
        }
        composable<FriendDestination> { FriendRoute(back) }
        composable<AddFriendDestination> { AddFriendRoute(back) }
        composable<RoomDestination> { RoomRoute(back) }
        composable<OnlineDestination> { OnlineRoute(back) }
    }
}

@Composable
private fun SessionBanner(title: String, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .background(IronColors.Chalk)
            .heightIn(min = 52.dp)
            .padding(horizontal = ScreenPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.session_in_progress, title),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = IronColors.Black,
        )
        Icon(IronIcons.Forward, contentDescription = null, tint = IronColors.Black)
    }
}

@Composable
private fun TabBar(current: Tab, onOpen: (Tab) -> Unit) {
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    Column(Modifier.background(IronColors.Black).windowInsetsPadding(insets)) {
        HorizontalDivider(color = IronColors.Edge)
        Row(Modifier.fillMaxWidth().height(64.dp).selectableGroup()) {
            Tab.entries.forEach { tab ->
                val color by animateColorAsState(if (tab == current) IronColors.Chalk else IronColors.ChalkMuted, label = "tab")
                val lift = animateFloatAsState(if (tab == current) 1f else 0f, spring(0.5f, Spring.StiffnessMedium), label = "lift")
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(tab == current, role = Role.Tab) { onOpen(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(tab.icon, contentDescription = null, Modifier.graphicsLayer { translationY = -3.dp.toPx() * lift.value }, color)
                    Text(
                        stringResource(tab.label),
                        style = if (tab == current) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                        color = color,
                    )
                }
            }
        }
    }
}

private const val TRANSITION_MILLIS = 150
private const val SLIDE_MILLIS = 260
private const val SLIDE_PART = 5
private const val TAB_LIGHT = 0.2f
