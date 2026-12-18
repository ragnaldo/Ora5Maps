package br.ora5maps.app.car

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.TEST_NOW
import br.ora5maps.app.testing.TestContainer
import br.ora5maps.app.testing.await
import br.ora5maps.app.testing.straightRoute
import br.ora5maps.core.car.CarOverrides
import br.ora5maps.core.car.Ora5Version
import br.ora5maps.core.energy.TripRecord
import br.ora5maps.core.plan.PlanRequest
import br.ora5maps.core.plan.PlanResult
import br.ora5maps.core.plan.SocPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import org.robolectric.annotation.GraphicsMode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class CarViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val container = TestContainer()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val vm by lazy { CarViewModel(container.settings, container.calibration, container.trip, context, now = { TEST_NOW }) }

    @Test fun todayKmUsesFactor() = runTest {
        container.calibration.add(TripRecord(1, 100.0, 100.0, 104.0))
        assertEquals(336, vm.ui.await { it.trips == 1 }.todayKm)
    }

    @Test fun switchToBev45() = runTest {
        vm.setVersion(Ora5Version.BEV45)
        assertEquals(293.0, vm.ui.await { it.version == Ora5Version.BEV45 }.inmetroKm)
    }

    @Test fun registerFromPanel() = runTest {
        vm.registerTrip(RegisterInput.KmPerKwh(150.0, 5.0))
        assertEquals(1, vm.ui.await { it.trips == 1 }.trips)
        val r = container.calibration.records.first().single()
        assertEquals(30.0, r.actualKwh, 1e-9)
        assertEquals(150.0 * 58.3 / 349.0, r.predictedKwh, 1e-6)
    }

    @Test fun registerUsesLastActiveTrip() = runTest {
        val route = straightRoute(200.0)
        val plan = PlanResult.Ok(emptyList(), 40.0, 0L, 200.0, 120.0, 0.0, 120.0, 40.0, 0.0, 20.0, listOf(SocPoint(0.0, 80.0)), rawKwhNoFactor = 40.0)
        container.trip.start(PlanRequest(route, 80.0, departureEpochMs = 0L), plan)
        container.trip.stop()
        vm.registerTrip(RegisterInput.Soc(100.0, 80.0, 50.0))
        vm.ui.await { it.trips == 1 }
        val r = container.calibration.records.first().single()
        assertEquals(20.0, r.predictedKwh, 1e-6)
        assertEquals(58.3 * 0.30, r.actualKwh, 1e-6)
    }

    @Test fun oldTripIsNotABaseline() = runTest {
        val route = straightRoute(200.0)
        val plan = PlanResult.Ok(emptyList(), 40.0, 0L, 200.0, 120.0, 0.0, 120.0, 40.0, 0.0, 20.0, listOf(SocPoint(0.0, 80.0)), rawKwhNoFactor = 40.0)
        container.trip.start(PlanRequest(route, 80.0, departureEpochMs = 0L), plan)
        container.trip.stop()
        val dayLater = CarViewModel(container.settings, container.calibration, container.trip, context, now = { TEST_NOW + 25 * 3_600_000L })
        dayLater.registerTrip(RegisterInput.Soc(100.0, 80.0, 50.0))
        dayLater.ui.await { it.trips == 1 }
        assertEquals(100.0 * 58.3 / 349.0, container.calibration.records.first().single().predictedKwh, 1e-6)
    }

    @Test fun editOnlyChangesCurrentVersion() = runTest {
        vm.edit(CarOverrides(batteryHealthPct = 90.0))
        assertEquals(58.3 * 0.9, vm.ui.await { it.car.batteryHealthPct == 90.0 }.car.usableKwh, 1e-6)
        vm.setVersion(Ora5Version.BEV45)
        assertEquals(100.0, vm.ui.await { it.version == Ora5Version.BEV45 }.car.batteryHealthPct)
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun setPhotoShrinksBigPhoto() = runTest {
        val uri = Uri.parse("content://fotos/1")
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(3200, 2400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val bytes = png.toByteArray()
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(bytes) }
        vm.setPhoto(uri)
        val path = vm.ui.await { it.photo != null }.photo!!
        assertTrue(path.endsWith("ora5_photo.jpg"))
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
        assertEquals(1600, maxOf(o.outWidth, o.outHeight))
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun notAnImageKeepsOldPhoto() = runTest {
        val uri = Uri.parse("content://fotos/2")
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }
        vm.setPhoto(uri)
        Thread.sleep(500) // cópia no IO, em tempo real
        assertEquals(null, container.settings.settings.first().carPhotoPath)
    }

    @Test fun sampleSizeKeepsAtLeastTarget() {
        assertEquals(2, sampleSizeFor(4000, 3000, 1600))
        assertEquals(1, sampleSizeFor(1000, 800, 1600))
        assertEquals(16, sampleSizeFor(8000, 6000, 400))
    }
}
