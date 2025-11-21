package sansino.sansino.controler.paymentControler

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.*
import sansino.sansino.components.ServiceResponse
import sansino.sansino.components.dto.VerifyResult
import sansino.sansino.servise.payment.ZarinPalService

@RestController
@RequestMapping("/api/payment")
class PaymentApiController(
    private val zarinPalService: ZarinPalService,
) {

    @PostMapping("/start")
    fun startPayment(
        @RequestHeader("Authorization") authHeader: String?,
        @RequestParam reservationId: Long
    ): ServiceResponse<String> {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ServiceResponse(status = HttpStatus.UNAUTHORIZED, message = "توکن معتبر نیست")
        }

        val token = authHeader.substring(7)
        val paymentUrl = zarinPalService.requestPayment(reservationId, token)
        return ServiceResponse(data = listOf(paymentUrl), status = HttpStatus.OK)
    }

    @GetMapping("/verify")
    fun verify(
        @RequestParam("Authority") authority: String,
        @RequestParam("Status") status: String
    ): ServiceResponse<VerifyResult> = try {
        val result = zarinPalService.verifyPayment(authority, status)
        ServiceResponse(data = listOf(result), status = HttpStatus.OK)
    } catch (e: Exception) {
        ServiceResponse(status = HttpStatus.BAD_REQUEST, message = "${e.message}")
    }
}
