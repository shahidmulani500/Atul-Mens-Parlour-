package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.LocalSalonStore
import com.example.data.SalonRuleException
import com.example.firebase.SalonAiJsonParser
import com.example.i18n.SalonStrings
import com.example.i18n.SalonTranslator
import com.example.model.AppLanguage
import com.example.model.Booking
import com.example.model.ShopSettings
import com.example.model.UserProfile
import com.example.util.ReceiptGenerator
import com.example.util.SalonTimeAndValidation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AtulSalonV3FeaturesTest {

  private fun futureIsoDate(daysAhead: Int = 6): String {
    val cal = SalonTimeAndValidation.nowCalendarIst()
    cal.add(Calendar.DAY_OF_YEAR, daysAhead)
    return SalonTimeAndValidation.formatDateIso(cal.time)
  }

  private fun createTestStore(): Pair<LocalSalonStore, Pair<UserProfile, UserProfile>> {
    val admin = UserProfile(
      id = "v3-admin-1",
      fullName = "Atul Tathe",
      firstName = "Atul",
      mobile = "9028502770",
      email = "admin@atulsalon.test",
      username = "Atul2026",
      role = "admin",
      phoneVerified = true,
    )
    val customer = UserProfile(
      id = "v3-cust-1",
      fullName = "Aarav Kulkarni",
      firstName = "Aarav",
      mobile = "9876543210",
      email = "aarav@atulsalon.test",
      role = "customer",
      phoneVerified = true,
    )
    val other = UserProfile(
      id = "v3-cust-2",
      fullName = "Meera Joshi",
      firstName = "Meera",
      mobile = "9890112233",
      email = "meera@atulsalon.test",
      role = "customer",
      phoneVerified = true,
    )
    val store = LocalSalonStore(
      seedUsers = listOf(admin, customer, other),
      seedPasswordPlaintext = mapOf(
        admin.id to "AdminPass1",
        customer.id to "CustPass1",
        other.id to "OtherPass1",
      ),
    )
    return store to (admin to customer)
  }

  @Test
  fun aiStyleAdvisor_parsesTop5RankedRecommendations_and_normalizesFaceShape() {
    val sampleJson = """
      ```json
      {
        "is_photo_clear": true,
        "photo_quality_feedback": "Good natural front lighting.",
        "face_shape": "oval",
        "face_proportions": "Balanced forehead, cheekbones, and jawline",
        "hairline_visibility": "Clearly visible",
        "existing_hairstyle": "Short side crop",
        "hair_length": "Short-Medium",
        "visible_hair_texture": "Slightly wavy",
        "compatibility_summary": "Balanced proportions suit structured volume on top.",
        "recommendations": [
          {
            "rank": 2,
            "hairstyle_name": "Side-Swept Taper",
            "why_it_suits": "Follows natural wave gently.",
            "styling_requirements": "Light cream",
            "maintenance_level": "Low",
            "hair_length_required": "Short",
            "suggested_service_id": "svc-haircut",
            "suggested_service_name": "Haircut"
          },
          {
            "rank": 1,
            "hairstyle_name": "Textured Quiff Fade",
            "why_it_suits": "Adds flattering height without widening the face.",
            "styling_requirements": "Blow-dry with matte clay",
            "maintenance_level": "Medium",
            "hair_length_required": "Medium",
            "suggested_service_id": "svc-haircut",
            "suggested_service_name": "Haircut"
          }
        ],
        "alternative_styles": ["Classic Crew Cut", "Tapered Scissor Cut"],
        "disclaimer": "Approximate styling guidance only."
      }
      ```
    """.trimIndent()

    val parsed = SalonAiJsonParser.parseFaceAnalysis(sampleJson)
    assertTrue(parsed.isPhotoClear)
    assertEquals("Oval", parsed.faceShape)
    assertEquals(2, parsed.recommendations.size)
    assertEquals(1, parsed.recommendations[0].rank)
    assertEquals("Textured Quiff Fade", parsed.recommendations[0].hairstyleName)
    assertEquals(2, parsed.recommendations[1].rank)
    assertEquals(2, parsed.alternativeStyles.size)
  }

  @Test
  fun emailUpdate_validatesAndPreventsDuplicates_withoutModifyingOtherUsers() = runBlocking {
    val (store, users) = createTestStore()
    val (admin, customer) = users

    try {
      store.updateEmail(customer.id, "invalid-email")
      fail("Expected invalid email rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("valid", ignoreCase = true))
    }

    // Reject another user's email
    try {
      store.updateEmail(customer.id, "meera@atulsalon.test")
      fail("Expected duplicate email rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("already", ignoreCase = true))
    }

    // Valid unique email updates only customer
    val result = store.updateEmail(customer.id, "aarav.new@atulsalon.test")
    assertEquals("aarav.new@atulsalon.test", result.profile.email)
    val all = store.fetchAllCustomers()
    assertEquals(admin.email, all.first { it.id == admin.id }.email)
    assertEquals("meera@atulsalon.test", all.first { it.id == "v3-cust-2" }.email)
  }

  @Test
  fun reviewModeration_enforcesCompletedOnly_duplicateCheck_pendingDefault_andVisibility() = runBlocking {
    val (store, users) = createTestStore()
    val (_, customer) = users
    val date = futureIsoDate(6)

    val b1 = store.createBooking(
      customer = customer,
      serviceId = "svc-haircut",
      bookingDate = date,
      startTime = "10:00",
      paymentMethod = "cash",
      utrReference = null,
      customerNote = null,
      offerId = null,
      selectedHairstyle = "Textured Quiff Fade",
      hairstyleNotes = "Tapered sides",
    )
    assertEquals("Textured Quiff Fade", b1.selectedHairstyle)

    store.adminUpdateBooking(b1.id, "confirmed")
    store.adminUpdateBooking(b1.id, "completed")

    val review = store.submitReview(
      bookingId = b1.id,
      customerId = customer.id,
      customerName = customer.fullName,
      rating = 5,
      comment = "Crisp fade and polite service.",
      serviceId = "svc-haircut",
      serviceName = "Haircut",
      stylistName = "Atul Tathe",
      serviceExperience = "Clean tools & punctual",
      stylistRating = 5,
      suggestions = "Keep it up",
    )
    // Forced pending on creation
    assertEquals("pending", review.approvalStatus)
    // Hidden from public feed until approved
    assertTrue(store.fetchReviews(includeHidden = false).isEmpty())
    assertEquals(1, store.fetchReviews(includeHidden = true).size)

    // Prevent duplicate review for same booking
    try {
      store.submitReview(b1.id, customer.id, customer.fullName, 4, "Second try")
      fail("Expected duplicate review rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("already", ignoreCase = true))
    }

    // Admin approves -> appears in public feed
    store.moderateReview(review.id, "approved", isVisible = true, moderationNote = "Verified visit")
    val publicReviews = store.fetchReviews(includeHidden = false)
    assertEquals(1, publicReviews.size)
    assertEquals("approved", publicReviews[0].approvalStatus)
    assertEquals("Verified visit", publicReviews[0].moderationNote)

    // Admin hides -> disappears from public feed while staying approved
    store.toggleReviewVisibility(review.id, false)
    assertTrue(store.fetchReviews(includeHidden = false).isEmpty())

    // Admin rejects with note
    store.moderateReview(review.id, "rejected", isVisible = false, moderationNote = "Policy check")
    val rejected = store.fetchReviews(includeHidden = true).first { it.id == review.id }
    assertEquals("rejected", rejected.approvalStatus)
    assertFalse(rejected.isVisible)

    // Admin deletes
    store.deleteReview(review.id)
    assertTrue(store.fetchReviews(includeHidden = true).isEmpty())
  }

  @Test
  fun bookingLimit_max2Pending_ignoresConfirmedAndCancelled_andFreesSlotOnCancel() = runBlocking {
    val (store, users) = createTestStore()
    val (_, customer) = users
    val date = futureIsoDate(7)

    // Confirmed + Completed bookings do NOT count toward the 2 pending limit
    val bConfirmed = store.createBooking(customer, "svc-haircut", date, "09:30", "cash", null, null, null)
    store.adminUpdateBooking(bConfirmed.id, "confirmed")

    val bCompleted = store.createBooking(customer, "svc-shave", date, "10:15", "cash", null, null, null)
    store.adminUpdateBooking(bCompleted.id, "confirmed")
    store.adminUpdateBooking(bCompleted.id, "completed")

    val p1 = store.createBooking(customer, "svc-beard-trim", date, "11:00", "cash", null, null, null)
    val p2 = store.createBooking(customer, "svc-hair-wash", date, "12:00", "cash", null, null, null)
    assertEquals("pending", p1.status)
    assertEquals("pending", p2.status)

    // 3rd pending rejected
    try {
      store.createBooking(customer, "svc-cleanup", date, "13:00", "cash", null, null, null)
      fail("Expected max 2 pending rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("2 pending", ignoreCase = true))
    }

    // Cancel p2 -> allows creating a replacement pending booking
    store.cancelBooking(customer.id, p2.id)
    val p3 = store.createBooking(customer, "svc-cleanup", date, "17:30", "cash", null, null, null)
    assertEquals("pending", p3.status)
  }

  @Test
  fun changePassword_requiresExactCurrentPassword_andRejectsWrongPasswordWithExactMessage() = runBlocking {
    val (store, users) = createTestStore()
    val (_, customer) = users

    try {
      store.changePassword(customer.id, "WrongCurrent1", "NewPass123")
      fail("Expected wrong current password rejection")
    } catch (e: SalonRuleException) {
      assertEquals("Your current password is incorrect. Please try again.", e.message)
    }

    store.changePassword(customer.id, "CustPass1", "UpdatedPass9")
    val (_, loggedIn) = store.signIn(customer.email, "UpdatedPass9")
    assertEquals(customer.id, loggedIn.id)
  }

  @Test
  fun receiptGenerator_neverMarksPendingOrVerificationPendingAsPaid_andGeneratesLocalizedPdfsAndQr() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settings = ShopSettings()

    val pendingUpi = Booking(
      id = "b-upi",
      bookingCode = "AT-105",
      customerId = "c1",
      walkInName = "Aarav Kulkarni",
      walkInMobile = "9876543210",
      serviceId = "svc-haircut",
      serviceName = "Haircut",
      priceInr = 150,
      durationMinutes = 30,
      offerId = null,
      discountInr = 15,
      finalPriceInr = 135,
      bookingDate = "2026-12-28",
      startTime = "11:00",
      endTime = "11:30",
      status = "pending",
      paymentMethod = "upi",
      paymentStatus = "verification_pending",
      utrReference = "436219876543",
      rejectionReason = null,
      customerNote = null,
      requestedRescheduleDate = null,
      requestedRescheduleTime = null,
      isWalkIn = false,
      selectedHairstyle = "Textured Quiff Fade",
    )

    val unpaidReceipt = ReceiptGenerator.buildReceiptData(pendingUpi, null, settings)
    assertEquals("RCP-AT-105", unpaidReceipt.receiptNumber)
    assertEquals(0, unpaidReceipt.amountPaidInr)
    assertEquals(135, unpaidReceipt.balanceDueInr)
    assertEquals("Textured Quiff Fade", unpaidReceipt.selectedHairstyle)

    val paidBooking = pendingUpi.copy(status = "confirmed", paymentStatus = "paid")
    val paidReceipt = ReceiptGenerator.buildReceiptData(paidBooking, null, settings)
    assertEquals(135, paidReceipt.amountPaidInr)
    assertEquals(0, paidReceipt.balanceDueInr)

    val qrBitmap = ReceiptGenerator.generateQrBitmap(paidReceipt.verificationPayload, 180)
    assertEquals(180, qrBitmap.width)
    assertEquals(180, qrBitmap.height)

    val mrTranslator = SalonTranslator(AppLanguage.MR)
    val receiptPdf = ReceiptGenerator.createReceiptPdfFile(context, unpaidReceipt, mrTranslator)
    assertTrue(receiptPdf.exists() && receiptPdf.length() > 100L)

    val hiTranslator = SalonTranslator(AppLanguage.HI)
    val catalogPdf = ReceiptGenerator.createTranslatedCatalogPdf(
      context,
      com.example.data.SampleCatalogData.defaultServices(),
      emptyList(),
      settings,
      hiTranslator,
    )
    assertTrue(catalogPdf.exists() && catalogPdf.length() > 100L)

    val summaryPdf = ReceiptGenerator.createTranslatedAppointmentsSummaryPdf(
      context,
      listOf(pendingUpi, paidBooking),
      settings,
      null,
      mrTranslator,
    )
    assertTrue(summaryPdf.exists() && summaryPdf.length() > 100L)
  }

  @Test
  fun salonStrings_has100PercentKeyAndPlaceholderParityAcrossEnMrHi() {
    val enKeys = SalonStrings.en.keys
    val missingMr = enKeys - SalonStrings.mr.keys
    val missingHi = enKeys - SalonStrings.hi.keys
    val extraMr = SalonStrings.mr.keys - enKeys
    val extraHi = SalonStrings.hi.keys - enKeys

    assertTrue("Missing MR keys: $missingMr", missingMr.isEmpty())
    assertTrue("Missing HI keys: $missingHi", missingHi.isEmpty())
    assertTrue("Extra MR keys: $extraMr", extraMr.isEmpty())
    assertTrue("Extra HI keys: $extraHi", extraHi.isEmpty())

    val placeholderRegex = Regex("""\{[0-9]+\}""")
    enKeys.forEach { key ->
      val enPh = placeholderRegex.findAll(SalonStrings.en[key].orEmpty()).map { it.value }.sorted().toList()
      val mrPh = placeholderRegex.findAll(SalonStrings.mr[key].orEmpty()).map { it.value }.sorted().toList()
      val hiPh = placeholderRegex.findAll(SalonStrings.hi[key].orEmpty()).map { it.value }.sorted().toList()
      assertEquals("MR placeholder mismatch for $key", enPh, mrPh)
      assertEquals("HI placeholder mismatch for $key", enPh, hiPh)
    }

    // Verify critical required user-facing copy in EN
    assertNotNull(SalonStrings.en["wrong_current_password"] ?: SalonStrings.en["err_current_password_required"])
    assertEquals("English", AppLanguage.EN.nativeLabel)
    assertEquals("मराठी", AppLanguage.MR.nativeLabel)
    assertEquals("हिन्दी", AppLanguage.HI.nativeLabel)

    // Verify Atul Advisor rebranding & exact Meet Atul Advisor intro copy across EN/MR/HI
    listOf(SalonStrings.en, SalonStrings.mr, SalonStrings.hi).forEach { dict ->
      assertEquals("Atul Advisor", dict["ai_advisor_title"])
      dict.values.forEach { text ->
        assertFalse("Found old Style Advisor branding: $text", text.contains("Style Advisor", ignoreCase = true))
        assertFalse("Found old स्टाइल सल्लागार branding: $text", text.contains("स्टाइल सल्लागार"))
        assertFalse("Found old स्टाइल सलाहकार branding: $text", text.contains("स्टाइल सलाहकार"))
      }
    }
    assertEquals(
      "Your Personal AI Hairstyle & Style Recommendation Assistant",
      SalonStrings.en["ai_advisor_subtitle"],
    )
    assertEquals("Meet Atul Advisor", SalonStrings.en["ai_intro_title"])
    assertEquals(
      "Discover hairstyles that match your face shape and personal style.",
      SalonStrings.en["ai_intro_subtitle"],
    )
    assertEquals("Find My Perfect Hairstyle", SalonStrings.en["ai_intro_cta"])
    assertEquals("Preparing your selfie...", SalonStrings.en["ai_stage_preparing"])
    assertEquals("Analyzing your facial features...", SalonStrings.en["ai_stage_analyzing"])
    assertEquals("Finding hairstyles that suit you...", SalonStrings.en["ai_stage_finding"])
    assertEquals("Preparing your personalized recommendations...", SalonStrings.en["ai_stage_recommendations"])
  }

  @Test
  fun atulAdvisorImageOptimizer_scalesAndRotatesSelfieWithinBudgets_andRejectsInvalidDimensions() {
    val rawBitmap = android.graphics.Bitmap.createBitmap(2400, 1800, android.graphics.Bitmap.Config.ARGB_8888)
    rawBitmap.eraseColor(android.graphics.Color.rgb(120, 95, 80))

    val payload = com.example.firebase.SalonAiImageOptimizer.optimizeBitmapPair(
      rawBitmap = rawBitmap,
      rotationDegrees = 90f,
      originalBytes = 2400 * 1800 * 4,
    )

    // Rotated 90 deg: height becomes width-side, max dims strictly enforced
    assertTrue(maxOf(payload.analysisBitmap.width, payload.analysisBitmap.height) <= 512)
    assertTrue(maxOf(payload.tryOnBitmap.width, payload.tryOnBitmap.height) <= 768)
    assertTrue("Expected rotated portrait aspect ratio", payload.tryOnBitmap.height > payload.tryOnBitmap.width)
    assertTrue("Expected compressed bytes < original", payload.optimizedBytes in 100 until payload.originalBytes)
    assertEquals(64, payload.photoHash.length)
    assertTrue(payload.prepTimeMs >= 1L)

    // Determinism of SHA-256 hash
    assertEquals(
      com.example.firebase.SalonAiImageOptimizer.sha256Hex(byteArrayOf(1, 2, 3, 4)),
      com.example.firebase.SalonAiImageOptimizer.sha256Hex(byteArrayOf(1, 2, 3, 4)),
    )
  }

  @Test
  fun atulAdvisorViewModel_enforcesConsent_usesSessionCache_andSupportsCancelAndReset() {
    val vm = com.example.firebase.SalonAiViewModel()
    val services = com.example.data.SampleCatalogData.defaultServices()

    // Missing photo rejected safely
    vm.analyzeSelfie(services, "English")
    assertTrue(vm.analysisState.value is com.example.firebase.FaceAnalysisUiState.Error)

    val bmp = android.graphics.Bitmap.createBitmap(800, 800, android.graphics.Bitmap.Config.ARGB_8888)
    val payload = com.example.firebase.SalonAiImageOptimizer.optimizeBitmapPair(bmp, originalBytes = 800 * 800 * 4)
    vm.setPreparedSelfieForTest(payload)

    // Missing consent rejected while keeping photo loaded
    vm.analyzeSelfie(services, "English")
    assertTrue(vm.analysisState.value is com.example.firebase.FaceAnalysisUiState.Error)
    assertNotNull(vm.photoBitmap.value)

    // Seed session cache -> instant cache hit with telemetry recorded
    val sampleResult = SalonAiJsonParser.parseFaceAnalysis(
      """
      {
        "is_photo_clear": true,
        "face_shape": "Oval",
        "face_proportions": "Balanced thirds",
        "hairline_visibility": "Visible",
        "existing_hairstyle": "Crop",
        "hair_length": "Medium",
        "visible_hair_texture": "Wavy",
        "compatibility_summary": "Ideal symmetry",
        "recommendations": [
          { "rank": 1, "hairstyle_name": "Textured Crop Fade", "why_it_suits": "Clean balance", "styling_requirements": "Matte clay", "maintenance_level": "Low", "hair_length_required": "Short", "suggested_service_id": "svc-haircut", "suggested_service_name": "Haircut" }
        ],
        "alternative_styles": ["Side Part"]
      }
      """.trimIndent()
    )
    vm.seedAnalysisCacheForTest(payload.photoHash, services, "English", sampleResult)
    vm.setConsent(true)
    vm.analyzeSelfie(services, "English")

    val successState = vm.analysisState.value as? com.example.firebase.FaceAnalysisUiState.Success
    assertNotNull(successState)
    assertEquals("Oval", successState!!.result.faceShape)
    assertTrue(vm.metrics.value.analysisCacheHit)
    assertTrue(vm.metrics.value.optimizedBytes > 0)

    // Remove photo clears consent, metrics, and bitmap cleanly
    vm.removePhoto()
    assertNull(vm.photoBitmap.value)
    assertFalse(vm.consentGiven.value)
    assertTrue(vm.analysisState.value is com.example.firebase.FaceAnalysisUiState.Idle)
  }
}
