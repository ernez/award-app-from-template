package pl.piomin.services.myaward.shopper.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.koin.android.ext.android.get
import org.koin.compose.viewmodel.koinViewModel
import org.publicvalue.multiplatform.oidc.appsupport.AndroidCodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import pl.piomin.services.myaward.shopper.ShopperApp

/** Hosts the Shopper app. The OIDC flow factory must be registered with the activity in onCreate. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        (get<CodeAuthFlowFactory>() as AndroidCodeAuthFlowFactory).registerActivity(this)
        setContent { ShopperApp(viewModel = koinViewModel()) }
    }
}
