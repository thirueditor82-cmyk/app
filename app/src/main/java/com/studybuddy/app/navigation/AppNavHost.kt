package com.studybuddy.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.studybuddy.app.chat.ChatScreen
import com.studybuddy.app.focusguard.ui.FocusGuardInfoScreen
import com.studybuddy.app.focusguard.ui.FocusGuardScreen
import com.studybuddy.app.onboarding.OnboardingScreen
import com.studybuddy.app.reports.ReportsScreen
import com.studybuddy.app.settings.SettingsScreen
import com.studybuddy.app.tools.ToolsScreen
import com.studybuddy.app.tools.examprep.ExamPrepScreen
import com.studybuddy.app.tools.flashcards.FlashcardsScreen
import com.studybuddy.app.tools.planner.PlannerScreen
import com.studybuddy.app.tools.problemsolver.ProblemSolverScreen
import com.studybuddy.app.tools.quiz.QuizScreen
import com.studybuddy.app.tools.summariser.SummariserScreen
import com.studybuddy.app.tools.tips.StudyTipsScreen
import com.studybuddy.app.tools.writing.WritingHelperScreen
import com.studybuddy.app.ui.theme.Sb

/** Top-level destinations the drawer and tools can open. */
interface Navigator {
    fun open(route: String)
    fun back()
}

private fun NavHostController.asNavigator() = object : Navigator {
    override fun open(route: String) = navigate(route) { launchSingleTop = true }
    override fun back() { if (!popBackStack()) navigate(Routes.chat()) }
}

@Composable
fun AppNavHost(startDestination: String) {
    val nav = rememberNavController()
    val navigator = remember(nav) { nav.asNavigator() }
    val slide = tween<androidx.compose.ui.unit.IntOffset>(Sb.MotionMs)
    val fade = tween<Float>(Sb.MotionMs)

    NavHost(
        navController = nav,
        startDestination = startDestination,
        enterTransition = { fadeIn(fade) + slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, slide, initialOffset = { it / 8 }) },
        exitTransition = { fadeOut(fade) },
        popEnterTransition = { fadeIn(fade) },
        popExitTransition = { fadeOut(fade) + slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, slide, targetOffset = { it / 8 }) },
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onFinished = {
                nav.navigate(Routes.chat()) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(
            Routes.CHAT,
            arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = -1L }),
        ) { ChatScreen(navigator) }
        composable(Routes.TOOLS) { ToolsScreen(navigator) }
        composable(Routes.PROBLEM) { ProblemSolverScreen(navigator) }
        composable(
            Routes.QUIZ,
            arguments = listOf(navArgument("topic") { type = NavType.StringType; defaultValue = "" }),
        ) { QuizScreen(navigator) }
        composable(
            Routes.FLASHCARDS,
            arguments = listOf(navArgument("fromNotes") { type = NavType.BoolType; defaultValue = false }),
        ) { FlashcardsScreen(navigator) }
        composable(Routes.SUMMARISER) { SummariserScreen(navigator) }
        composable(Routes.PLANNER) { PlannerScreen(navigator) }
        composable(Routes.EXAM) { ExamPrepScreen(navigator) }
        composable(Routes.WRITING) { WritingHelperScreen(navigator) }
        composable(Routes.TIPS) { StudyTipsScreen(navigator) }
        composable(Routes.FOCUS) { FocusGuardScreen(navigator) }
        composable(Routes.FOCUS_INFO) { FocusGuardInfoScreen(navigator) }
        composable(Routes.REPORTS) { ReportsScreen(navigator) }
        composable(Routes.SETTINGS) { SettingsScreen(navigator) }
    }
}
