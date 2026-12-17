package com.pantrymate

import android.graphics.Bitmap
import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pantrymate.ui.*
import com.pantrymate.viewmodel.PantryViewModel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Device smoke coverage for XML inflation, navigation, sheets and shared demo edits. */
@RunWith(AndroidJUnit4::class)
class UiFlowTest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    @Before fun launch() {
        scenario=ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { ViewModelProvider(it)[PantryViewModel::class.java].demo() }
    }
    @After fun close() { scenario.close() }
    private fun navigate(id: Int,args: Bundle?=null) {
        scenario.onActivity { activity ->
            val host=activity.supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
            host.navController.navigate(id,args,navOptions { popUpTo(R.id.nav_graph) { inclusive=true }; launchSingleTop=true })
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
    private fun capture(name: String) {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(500,5000)
        val directory=File(instrumentation.targetContext.getExternalFilesDir(null),"ui-screenshots").apply { mkdirs() }
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap -> File(directory,"$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }; bitmap.recycle() }
    }
    @Test fun missingFirebaseKeepsAuthDisabledAndDemoAccessible() {
        var firebaseAvailable = false
        scenario.onActivity { firebaseAvailable = it.firebaseAvailable }
        org.junit.Assume.assumeFalse(firebaseAvailable)
        navigate(R.id.loginFragment)
        onView(withId(R.id.submit)).check(matches(org.hamcrest.Matchers.not(isEnabled())))
        onView(withId(R.id.error)).check(matches(withText(R.string.firebase_missing)))
        onView(withId(R.id.alternate)).perform(scrollTo(), click())
        onView(withId(R.id.submit)).check(matches(org.hamcrest.Matchers.not(isEnabled())))
        onView(withId(R.id.error)).check(matches(withText(R.string.firebase_missing)))
        onView(withId(R.id.demo)).perform(scrollTo(), click())
        scenario.onActivity { activity ->
            val host = activity.supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
            assertEquals(R.id.kitchenListFragment, host.navController.currentDestination?.id)
            assertTrue(ViewModelProvider(activity)[PantryViewModel::class.java].state.value.demo)
        }
    }

    @Test fun profileAndPreviouslyBrokenControlsWork() {
        scenario.onActivity {
            ViewModelProvider(it)[PantryViewModel::class.java]
                .demo("Anh Tuan", "anhtuan@example.com")
        }
        navigate(R.id.homeFragment)
        onView(withId(R.id.heading)).check(matches(withText("Hello, Anh Tuan")))
        onView(withId(R.id.statTwo)).perform(click())
        onView(withId(R.id.heading)).check(matches(withText(R.string.notifications)))
        androidx.test.espresso.Espresso.pressBack()
        onView(withId(R.id.secondary)).perform(scrollTo(), click())
        onView(withId(R.id.heading)).check(matches(withText(R.string.members)))
        onView(withText("Anh Tuan")).check(matches(isDisplayed()))
        androidx.test.espresso.Espresso.pressBack()
        onView(withId(R.id.statOne)).perform(scrollTo(), click())
        onView(withId(R.id.fab)).perform(click())
        onView(withId(R.id.title)).check(matches(withText(R.string.add_ingredient)))
        androidx.test.espresso.Espresso.pressBack()
        onView(withId(R.id.account)).perform(click())
        onView(withId(R.id.name)).check(matches(withText("Anh Tuan")))
        onView(withId(R.id.email)).check(matches(withText("anhtuan@example.com")))
        onView(withId(R.id.cancel)).perform(scrollTo(), click())
        scenario.recreate()
        onView(withId(R.id.account)).perform(click())
        onView(withId(R.id.name)).check(matches(withText("Anh Tuan")))
    }

    @Test fun authLinksNavigateInBothDirections() {
        navigate(R.id.loginFragment)
        onView(withId(R.id.alternate)).perform(scrollTo(), click())
        onView(withId(R.id.title)).check(matches(withText(R.string.signup_title)))
        onView(withId(R.id.alternate)).perform(scrollTo(), click())
        onView(withId(R.id.title)).check(matches(withText(R.string.welcome)))
    }

    @Test fun onlyOwnedKitchenHasDeleteActionAndConfirmation() {
        navigate(R.id.kitchenListFragment)
        onView(withContentDescription("More actions: Maple Street Kitchen")).check(matches(isDisplayed()))
        onView(withContentDescription("More actions: The Sunday Loft"))
            .check(matches(withEffectiveVisibility(Visibility.GONE)))
        onView(withContentDescription("More actions: Maple Street Kitchen")).perform(click())
        onView(withText(R.string.delete_kitchen)).check(matches(isDisplayed()))
        onView(withText(R.string.cancel)).perform(click())
        onView(withText("Maple Street Kitchen")).check(matches(isDisplayed()))
        onView(withContentDescription("More actions: Maple Street Kitchen")).perform(click())
        onView(withText(R.string.delete)).perform(click())
        scenario.onActivity { activity ->
            assertFalse(ViewModelProvider(activity)[PantryViewModel::class.java].state.value.kitchens
                .any { it.id == "maple" })
        }
    }

    @Test fun deletingOpenKitchenReturnsToKitchenList() {
        navigate(R.id.homeFragment)
        scenario.onActivity { activity ->
            ViewModelProvider(activity)[PantryViewModel::class.java].deleteKitchen("maple") {}
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        scenario.onActivity { activity ->
            val nav = (activity.supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment).navController
            assertEquals(R.id.kitchenListFragment, nav.currentDestination?.id)
        }
    }
    @Test fun purchaseTransferPrefillsFormAndCancelLeavesItemUnticked() {
        navigate(R.id.shoppingFragment)
        onView(withContentDescription("Mark purchased: Sourdough bread")).perform(click())
        onView(withId(R.id.title)).check(matches(withText(R.string.add_to_pantry)))
        onView(withId(R.id.name)).check(matches(withText("Sourdough bread")))
        onView(withId(R.id.quantity)).check(matches(withText("1")))
        scenario.recreate()
        onView(withId(R.id.name)).check(matches(withText("Sourdough bread")))
        androidx.test.espresso.Espresso.pressBack()
        scenario.onActivity { activity ->
            val state = ViewModelProvider(activity)[PantryViewModel::class.java].state.value
            assertFalse(state.current.shopping.first { it.name == "Sourdough bread" }.purchased)
            assertFalse(state.current.ingredients.any { it.name == "Sourdough bread" })
        }
    }

    @Test fun transferPurchasedItemToPantryRequiresExpiryAndPreventsDuplicate() {
        navigate(R.id.shoppingFragment)
        onView(isAssignableFrom(androidx.core.widget.NestedScrollView::class.java)).perform(swipeUp(), swipeUp())
        capture("shopping-before-transfer")
        onView(withContentDescription("More actions: Parmesan")).perform(click())
        capture("transfer-menu")
        onView(withText(R.string.add_to_pantry)).perform(click())
        onView(withId(R.id.name)).check(matches(withText("Parmesan")))
        onView(withId(R.id.save)).perform(scrollTo(), click())
        onView(withId(R.id.expiryLayout)).check(matches(hasDescendant(withText(R.string.date_required))))
        onView(withId(R.id.expiry)).perform(scrollTo(), click())
        onView(withId(com.google.android.material.R.id.confirm_button)).perform(click())
        scenario.recreate()
        onView(withId(R.id.save)).perform(scrollTo(), click())
        scenario.onActivity { activity ->
            val state = ViewModelProvider(activity)[PantryViewModel::class.java].state.value
            assertEquals(1, state.current.ingredients.count { it.name == "Parmesan" })
            assertFalse(state.current.shopping.any { it.name == "Parmesan" })
        }
        onView(withContentDescription("More actions: Parmesan"))
            .check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
    }
    @Test fun ingredientConflictSurvivesRecreationAndCanLoadLatest() {
        var original: com.pantrymate.data.model.Ingredient? = null
        scenario.onActivity { original = ViewModelProvider(it)[PantryViewModel::class.java].state.value.current.ingredients.first() }
        navigate(R.id.ingredientFormFragment, Bundle().apply { putString("ingredientId", original!!.id) })
        onView(withId(R.id.name)).perform(replaceText("My unsaved edit"), closeSoftKeyboard())
        scenario.onActivity {
            ViewModelProvider(it)[PantryViewModel::class.java].save(original!!.copy(name = "Other member edit"), original) {}
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        scenario.recreate()
        onView(withId(R.id.save)).perform(scrollTo(), click())
        onView(withText(R.string.ingredient_changed_title)).check(matches(isDisplayed()))
        onView(withText(R.string.keep_editing)).perform(click())
        onView(withId(R.id.name)).check(matches(withText("My unsaved edit")))
        onView(withId(R.id.save)).perform(scrollTo(), click())
        onView(withText(R.string.load_latest)).perform(click())
        onView(withId(R.id.name)).check(matches(withText("Other member edit")))
        onView(withId(R.id.save)).perform(scrollTo(), click())
        scenario.onActivity {
            val current = ViewModelProvider(it)[PantryViewModel::class.java].state.value.current.ingredients
                .first { item -> item.id == original!!.id }
            assertEquals(2L, current.revision)
        }
    }
    @Test fun screensInflateAndBottomNavigationIsScoped() {
        val screens=listOf(R.id.loginFragment to "login",R.id.signupFragment to "signup",R.id.kitchenListFragment to "kitchens",R.id.homeFragment to "home",R.id.kitchenMembersFragment to "members",R.id.inventoryFragment to "pantry",R.id.ingredientFormFragment to "ingredient",R.id.recipeFragment to "recipes",R.id.recipeDetailFragment to "recipe-detail",R.id.shoppingFragment to "shopping",R.id.notificationFragment to "notifications")
        screens.forEach { (id,name) ->
            navigate(id,if(id==R.id.recipeDetailFragment) Bundle().apply { putString("recipeId","pasta") } else null)
            val top=id in setOf(R.id.homeFragment,R.id.inventoryFragment,R.id.recipeFragment,R.id.shoppingFragment)
            onView(withId(R.id.bottomNavigation)).check(matches(withEffectiveVisibility(if(top) Visibility.VISIBLE else Visibility.GONE)))
            capture(name)
        }
    }
    @Test fun ingredientEditsAndRecipeShoppingUpdatesAreShared() {
        navigate(R.id.inventoryFragment)
        onView(withId(R.id.fab)).perform(click())
        onView(withId(R.id.name)).perform(replaceText("Test carrots"),closeSoftKeyboard())
        onView(withId(R.id.save)).perform(scrollTo(),click())
        onView(withId(R.id.expiryLayout)).check(matches(hasDescendant(withText(R.string.date_required))))
        onView(withId(R.id.expiry)).perform(scrollTo(),click())
        onView(withId(com.google.android.material.R.id.confirm_button)).perform(click())
        onView(withId(R.id.save)).perform(scrollTo(),click())
        scenario.onActivity { activity -> assertTrue(ViewModelProvider(activity)[PantryViewModel::class.java].state.value.current.ingredients.any { it.name=="Test carrots" }) }
        navigate(R.id.recipeDetailFragment,Bundle().apply { putString("recipeId","pasta") })
        onView(withId(R.id.primary)).perform(scrollTo(),click())
        scenario.onActivity { activity -> assertTrue(ViewModelProvider(activity)[PantryViewModel::class.java].state.value.current.shopping.any { it.name=="Parmesan" && !it.purchased }) }
        navigate(R.id.shoppingFragment)
        onView(withText("Shopping list")).check(matches(isDisplayed()))
    }
    @Test fun sheetsInflateAndShoppingSaveWorks() {
        navigate(R.id.shoppingFragment)
        onView(withId(R.id.fab)).perform(click())
        capture("shopping-item")
        onView(withId(R.id.name)).perform(replaceText("Apples"),closeSoftKeyboard())
        onView(withId(R.id.save)).perform(scrollTo(),click())
        scenario.onActivity { activity -> assertTrue(ViewModelProvider(activity)[PantryViewModel::class.java].state.value.current.shopping.any { it.name=="Apples" }) }
        navigate(R.id.kitchenListFragment)
        onView(withId(R.id.primary)).perform(scrollTo(),click()); capture("create-kitchen")
        onView(withId(R.id.cancel)).perform(scrollTo(),click())
        onView(withId(R.id.secondary)).perform(scrollTo(),click()); capture("join-kitchen")
        onView(withId(R.id.cancel)).perform(scrollTo(),click())
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        onView(withId(R.id.account)).perform(click())
        onView(withId(R.id.signOut)).perform(scrollTo()).check(matches(isDisplayed())); capture("account")
    }
    @Test fun topLevelNavigationAndBackWorkThroughVisibleControls() {
        navigate(R.id.kitchenListFragment)
        onView(withText("Maple Street Kitchen")).perform(click())
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(500,5000)
        onView(withId(R.id.inventoryFragment)).perform(click())
        onView(withId(R.id.heading)).check(matches(withText(R.string.my_pantry)))
        onView(withId(R.id.fab)).perform(click())
        onView(withId(R.id.bottomNavigation)).check(matches(withEffectiveVisibility(Visibility.GONE)))
        androidx.test.espresso.Espresso.pressBack()
        onView(withId(R.id.heading)).check(matches(withText(R.string.my_pantry)))
        onView(withId(R.id.recipeFragment)).perform(click())
        onView(withId(R.id.featureAction)).perform(click())
        capture("recipes-generated")
        onView(withText("Garden spinach pasta")).perform(scrollTo(),click())
        onView(withId(R.id.bottomNavigation)).check(matches(withEffectiveVisibility(Visibility.GONE)))
        androidx.test.espresso.Espresso.pressBack()
        onView(withId(R.id.shoppingFragment)).perform(click())
        onView(withId(R.id.shoppingFragment)).perform(click())
        scenario.onActivity { activity ->
            val host=activity.supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
            assertEquals(R.id.shoppingFragment,host.navController.currentDestination?.id)
        }
        onView(withId(R.id.account)).perform(click())
        onView(withId(R.id.switchKitchen)).perform(scrollTo(),click())
        onView(withText("The Sunday Loft")).perform(click())
        scenario.onActivity { activity -> assertEquals("loft",ViewModelProvider(activity)[PantryViewModel::class.java].state.value.selected) }
    }
}
