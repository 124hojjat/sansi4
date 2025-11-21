package sansino.sansino.controler.paymentControler

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam

@Controller
@RequestMapping("/payment")
class PaymentPageController {

    @GetMapping("/callback")
    fun callbackPage(
        @RequestParam("Authority") authority: String,
        @RequestParam("Status") status: String,
        model: Model
    ): String {

        model.addAttribute("authority", authority)
        model.addAttribute("status", status)

        return "checkPayment"   // templates/checkPayment.html
    }
}
