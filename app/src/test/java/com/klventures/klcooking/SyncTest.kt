package com.klventures.klcooking

import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SyncTest {
    @get:Rule val tmp = TemporaryFolder()
    private val fake = FakeDrive()
    private lateinit var server: MockWebServer
    private lateinit var api: DriveApi

    private class Device(dir: File, api: DriveApi) {
        val data = LocalData(dir)
        val engine = SyncEngine(api, data)
    }
    private lateinit var a: Device
    private lateinit var b: Device

    @Before fun setUp() {
        server = MockWebServer().apply { dispatcher = fake; start() }
        api = DriveApi(
            base = server.url("/drive/v3").toString().trimEnd('/'),
            uploadBase = server.url("/upload/drive/v3").toString().trimEnd('/'),
        )
        a = Device(tmp.newFolder("phoneA"), api)
        b = Device(tmp.newFolder("phoneB"), api)
    }

    @After fun tearDown() { server.shutdown() }

    private fun photoBytes(seed: Int) = ByteArray(2000) { ((it * 31 + seed) % 256).toByte() }

    private fun addRecipe(d: Device, id: String, title: String, withPhotos: Boolean = true): Recipe {
        var cover: Photo? = null
        var stepPhoto: Photo? = null
        if (withPhotos) {
            d.data.photoFile("cover-$id").writeBytes(photoBytes(1))
            d.data.photoFile("step-$id").writeBytes(photoBytes(2))
            cover = Photo("cover-$id", null, "Final dish")
            stepPhoto = Photo("step-$id", null, "Look for this colour")
        }
        val r = Recipe(
            id = id, title = title, cover = cover,
            ingredients = listOf(Ingredient("1 cup", "rice")),
            steps = listOf(Step("Rinse rice", 0, stepPhoto), Step("Simmer", 900, null)),
            updated = 1,
        )
        d.data.save(r, markDirty = true)
        return r
    }

    @Test fun firstSyncCreatesFolderUploadsPhotosAndRecipe() {
        addRecipe(a, "r1", "Rice")
        val res = a.engine.sync("tok")
        assertEquals(1, res.pushed)
        assertEquals(1, fake.files.values.count { it.mime == "application/vnd.google-apps.folder" })
        assertEquals(2, fake.photoFiles().size)
        assertEquals(1, fake.recipeFiles().size)
        val local = a.data.load("r1")!!
        assertNotNull(local.driveId)
        assertNotNull(local.cover?.d)
        assertNotNull(local.steps[0].photo?.d)
        assertEquals("Final dish", local.cover?.n)
        assertTrue(a.data.state().dirty.isEmpty())
        // photo bytes arrive intact (binary safe multipart)
        val uploaded = fake.files[local.cover!!.d!!]!!
        assertEquals("image/jpeg", uploaded.mime)
        assertTrue(photoBytes(1).contentEquals(uploaded.bytes))
        // files are private until shared
        assertTrue(fake.files.values.none { it.public })
    }

    @Test fun secondSyncWithNoChangesDoesNothing() {
        addRecipe(a, "r1", "Rice")
        a.engine.sync("tok")
        val before = fake.requests.size
        val res = a.engine.sync("tok")
        assertEquals(SyncEngine.Result(0, 0, 0), res)
        assertEquals(1, fake.files.values.count { it.mime == "application/vnd.google-apps.folder" })
        assertEquals(2, fake.photoFiles().size)
        assertTrue(fake.requests.drop(before).none { it.startsWith("POST") || it.startsWith("PATCH") })
    }

    @Test fun anotherPhonePullsTheRecipeWithPhotoNotes() {
        addRecipe(a, "r1", "Rice")
        a.engine.sync("tok")
        val res = b.engine.sync("tok")
        assertEquals(1, res.pulled)
        val r = b.data.load("r1")!!
        assertEquals("Rice", r.title)
        assertEquals("Look for this colour", r.steps[0].photo?.n)
        assertEquals(900, r.steps[1].timerSec)
        // folder is found, not duplicated
        assertEquals(1, fake.files.values.count { it.mime == "application/vnd.google-apps.folder" })
        // the photo is downloadable by id with the owner's token
        val bytes = api.download(r.cover!!.d!!, "tok", null)
        assertTrue(photoBytes(1).contentEquals(bytes))
    }

    @Test fun editOnOnePhoneReachesTheOther() {
        addRecipe(a, "r1", "Rice")
        a.engine.sync("tok")
        b.engine.sync("tok")
        val edited = a.data.load("r1")!!.copy(title = "Better Rice", updated = 99)
        a.data.save(edited, markDirty = true)
        assertEquals(1, a.engine.sync("tok").pushed)
        assertEquals(1, fake.recipeFiles().size)     // updated in place, not duplicated
        assertEquals(1, b.engine.sync("tok").pulled)
        assertEquals("Better Rice", b.data.load("r1")!!.title)
    }

    @Test fun newPhotoAddedLaterIsUploadedOnce() {
        addRecipe(a, "r1", "Rice", withPhotos = false)
        a.engine.sync("tok")
        assertEquals(0, fake.photoFiles().size)
        a.data.photoFile("late").writeBytes(photoBytes(3))
        val r = a.data.load("r1")!!
        a.data.save(r.copy(cover = Photo("late", null, "Added later")), markDirty = true)
        a.engine.sync("tok")
        assertEquals(1, fake.photoFiles().size)
        a.engine.sync("tok")
        assertEquals(1, fake.photoFiles().size)
    }

    @Test fun deleteOnOnePhoneRemovesItEverywhere() {
        addRecipe(a, "r1", "Rice")
        a.engine.sync("tok")
        b.engine.sync("tok")
        a.data.delete("r1")
        a.engine.sync("tok")
        assertEquals(0, fake.recipeFiles().size)
        val res = b.engine.sync("tok")
        assertEquals(1, res.removed)
        assertNull(b.data.load("r1"))
    }

    @Test fun offlineDeleteOfAnAlreadyMissingFileIsHarmless() {
        addRecipe(a, "r1", "Rice")
        a.engine.sync("tok")
        val driveId = a.data.load("r1")!!.driveId!!
        a.data.delete("r1")
        fake.files.remove(driveId)                 // someone else already deleted it
        a.engine.sync("tok")                       // 404 must not throw
        assertTrue(a.data.state().deleted.isEmpty())
    }

    @Test fun editedRecipeWhoseDriveFileVanishedIsRecreated() {
        addRecipe(a, "r1", "Rice", withPhotos = false)
        a.engine.sync("tok")
        fake.files.remove(a.data.load("r1")!!.driveId!!)
        a.data.save(a.data.load("r1")!!.copy(title = "Rice v2"), markDirty = true)
        a.engine.sync("tok")
        assertEquals(1, fake.recipeFiles().size)
        assertEquals("Rice v2", a.data.load("r1")!!.title)
    }

    @Test fun localEditsWinOverRemoteWhenBothChanged() {
        addRecipe(a, "r1", "Rice", withPhotos = false)
        a.engine.sync("tok")
        b.engine.sync("tok")
        a.data.save(a.data.load("r1")!!.copy(title = "From A"), markDirty = true)
        a.engine.sync("tok")
        b.data.save(b.data.load("r1")!!.copy(title = "From B"), markDirty = true)
        b.engine.sync("tok")   // B pushes its edit instead of being overwritten
        assertEquals("From B", b.data.load("r1")!!.title)
        a.engine.sync("tok")
        assertEquals("From B", a.data.load("r1")!!.title)
    }

    @Test fun sharingMakesRecipeAndPhotosPublicAndReadableWithJustAKey() {
        addRecipe(a, "r1", "Rice")
        a.engine.sync("tok")
        val r = a.engine.setShared("tok", "r1", true)
        assertTrue(r.shared)
        assertTrue(fake.files.values.filter { it.mime != "application/vnd.google-apps.folder" }.all { it.public })

        // a stranger (no login) reads it with only the API key
        val json = String(api.download(r.driveId!!, null, "key"), Charsets.UTF_8)
        val shared = Recipe.fromJson(org.json.JSONObject(json))
        assertEquals("Rice", shared.title)
        assertEquals("Final dish", shared.cover?.n)
        assertTrue(photoBytes(1).contentEquals(api.download(shared.cover!!.d!!, null, "key")))
    }

    @Test fun privateRecipesCannotBeReadWithJustAKey() {
        addRecipe(a, "r1", "Rice")
        a.engine.sync("tok")
        val id = a.data.load("r1")!!.driveId!!
        try { api.download(id, null, "key"); fail("should be hidden") } catch (e: DriveException) { assertEquals(404, e.code) }
    }

    @Test fun stopSharingHidesItAgain() {
        addRecipe(a, "r1", "Rice")
        a.engine.sync("tok")
        val r = a.engine.setShared("tok", "r1", true)
        a.engine.setShared("tok", "r1", false)
        assertTrue(fake.files.values.none { it.public })
        try { api.download(r.driveId!!, null, "key"); fail("should be hidden") } catch (e: DriveException) { assertEquals(404, e.code) }
        assertFalse(a.data.load("r1")!!.shared)
    }

    @Test fun photoAddedToSharedRecipeIsPublicToo() {
        addRecipe(a, "r1", "Rice", withPhotos = false)
        a.engine.sync("tok")
        a.engine.setShared("tok", "r1", true)
        a.data.photoFile("new").writeBytes(photoBytes(7))
        a.data.save(a.data.load("r1")!!.copy(cover = Photo("new", null, "x")), markDirty = true)
        a.engine.sync("tok")
        assertTrue(fake.photoFiles().single().public)
    }

    @Test fun badTokenIsReportedAs401() {
        addRecipe(a, "r1", "Rice")
        try { a.engine.sync("wrong"); fail() } catch (e: DriveException) { assertEquals(401, e.code) }
        // nothing lost: the recipe is still waiting to upload
        assertTrue("r1" in a.data.state().dirty)
    }

    @Test fun unicodeTitlesSurviveTheTrip() {
        val r = Recipe(id = "u1", title = "Café 🍲 ラーメン", steps = listOf(Step("über step", 0)), updated = 1)
        a.data.save(r, true)
        a.engine.sync("tok")
        b.engine.sync("tok")
        assertEquals(r.title, b.data.load("u1")!!.title)
        assertEquals("über step", b.data.load("u1")!!.steps[0].text)
    }
}
