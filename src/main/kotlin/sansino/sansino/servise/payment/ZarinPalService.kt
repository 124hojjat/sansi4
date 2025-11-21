package sansino.sansino.servise.payment

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.client.RestTemplate
import sansino.sansino.components.ExceptionMe
import sansino.sansino.components.JwtTokenUtils
import sansino.sansino.components.ServiceResponse
import sansino.sansino.components.dto.VerifyResult
import sansino.sansino.model.enums.ReservationStatue
import sansino.sansino.repository.report.ReportsRepository
import sansino.sansino.repository.reserve.ReservationRepository
import sansino.sansino.repository.reserve.UserRepository
import sansino.sansino.servise.reserve.TransActionService

@Service
class ZarinPalService {

    @Autowired
    private lateinit var reportsRepository: ReportsRepository

    //    todo :اینا باید بره یه جای امن نه اینجا
    private val merchantId = "1277ca74-2f5b-4b0d-895f-174cd3238cfe"
    private val callbackUrl = "https://sansi2.onrender.com/payment/callback"



    @Autowired
    private lateinit var transActionService: TransActionService

    @Autowired
    private lateinit var jwt: JwtTokenUtils

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var reservationRepository: ReservationRepository


    //    استفاده در کنترلر
    fun requestPayment(reservationId: Long, token: String): String {
        println("=== requestPayment START ===")
        println("reservationId: $reservationId, token: $token")

        val userId = jwt.getIdFromToken(token) ?: throw ExceptionMe("کاربر ناشناخته")
        println("userId extracted from token: $userId")

        val user = userRepository.findById(userId)
            .orElseThrow { ExceptionMe("کاربر یافت نشد") }
        println("user found: ${user.id}")

        if (!jwt.validateToken(token, user)) throw ExceptionMe("توکن نامعتبر یا منقضی شده")

        val reserve = reservationRepository.findById(reservationId)
        println("reservation status: ${reserve.get().status}")

        if (reserve.get().status == ReservationStatue.CONFIRMED) return "قبلا این رزرو پرداخت شده است"
        if (reserve.get().status == ReservationStatue.CANCELLED) return "این رزرو کنسل شده است دوباره رزرو کنید"

        val amount = reserve.get().amount
        println("amount for transaction: $amount")

        if (user.id != reserve.get().user.id) throw ExceptionMe("تراکنش برای شما نیست")

        val transaction = transActionService.initiatePayment(reservationId, amount.toString())
        println("transaction created with ID: ${transaction.id}")

        val client = RestTemplate()
        val request = mapOf(
            "merchant_id" to merchantId,
            "amount" to amount,
            "callback_url" to callbackUrl,
            "description" to "پرداخت رزرو شماره $reservationId",
            "email" to "",
            "mobile" to ""
        )

        val response = client.postForObject(
            "https://sandbox.zarinpal.com/pg/v4/payment/request.json",
            request,
            Map::class.java
        )
        println("Zarinpal request response: $response")

        val data = response?.get("data") as? Map<*, *>
            ?: throw IllegalStateException("Missing data in Zarinpal response")
        val code = data["code"] as? Int ?: throw IllegalStateException("No code in Zarinpal response")
        println("Zarinpal response code: $code")

        if (code != 100) {
            throw IllegalStateException("Payment request failed: ${data["message"]}")
        }

        val authority = data["authority"] as? String
            ?: throw IllegalStateException("Authority not received from Zarinpal")
        println("Authority received: $authority")

        transActionService.updateTransactionRef(transaction.id, authority)
        println("TransactionRef updated in DB")

        println("=== requestPayment END ===")
        return "https://sandbox.zarinpal.com/pg/StartPay/$authority"
    }


    fun verifyPayment(authority: String, status: String): VerifyResult {
        println("=== verifyPayment START ===")
        println("authority: $authority, status: $status")

        val transaction = transActionService.findByAuthority(authority)
            ?: throw ExceptionMe("تراکنش یافت نشد")
        println("transaction found: ${transaction.id}, amount: ${transaction.amount}")

        if (!status.equals("OK", ignoreCase = true)) {
            println("Status not OK, cancelling transaction")
            transActionService.handlePaymentCallback(authority, false)
            return VerifyResult(false, "پرداخت لغو شده است", transaction.id)
        }

        val client = RestTemplate()
        val request = mapOf(
            "merchant_id" to merchantId,
            "amount" to transaction.amount.toInt(),
            "authority" to authority
        )

        val response = client.postForObject(
            "https://sandbox.zarinpal.com/pg/v4/payment/verify.json",
            request,
            Map::class.java
        )
        println("Zarinpal verify response: $response")

        val data = response?.get("data") as? Map<*, *>
        val code = data?.get("code") as? Int
        val refId = data?.get("ref_id")?.toString()
        println("Zarinpal verify code: $code, refId: $refId")

        val result = if (code == 100) {
            println("Payment verified successfully")
            transActionService.handlePaymentCallback(authority, true)
            VerifyResult(true, "پرداخت با موفقیت انجام شد ✅", transaction.id, refId)
        } else {
            println("Payment verification failed")
            transActionService.handlePaymentCallback(authority, false)
            VerifyResult(false, "پرداخت توسط زرین پال تأیید نشد", transaction.id)
        }

        println("=== verifyPayment END ===")
        return result
    }



}


/*
*
    fun verifyPayment(authority: String, amount: Int): Boolean {
        val client = RestTemplate()
        val request = mapOf(
            "merchant_id" to merchantId,
            "amount" to amount,
            "authority" to authority
        )

        val response = client.postForObject(
            "https://sandbox.zarinpal.com/pg/v4/payment/verify.json",
            request,
            Map::class.java
        )

        val data = response?.get("data") as? Map<*, *>
        val code = data?.get("code") as? Int
        return code == 100
    }
*/