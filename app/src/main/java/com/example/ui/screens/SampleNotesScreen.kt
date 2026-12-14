package com.example.ui.screens
import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import com.example.ui.components.ProgressiveGlassTopBar
import com.example.ui.theme.GlassTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
@SuppressLint("SetJavaScriptEnabled")
@Composable fun SampleNotesScreen(onBack:()->Unit,onOpenPremium:()->Unit,modifier:Modifier=Modifier){
 BackHandler(onBack=onBack);val context=LocalContext.current
 val html=produceState<String?>(null){value=withContext(Dispatchers.IO){runCatching{context.assets.open("sample-notes/dna-replication.html").bufferedReader(Charsets.UTF_8).use{it.readText()}}.getOrNull()}}
 Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)){
  ProgressiveGlassTopBar("DNA Replication","Free sample notes · no sign-in",onBack)
  when{
   html.value==null->Column(Modifier.weight(1f).fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){CircularProgressIndicator(color=GlassTokens.accentTeal);Text("Preparing sample notes…",Modifier.padding(top=12.dp))}
   html.value!!.isBlank()->Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){Text("Sample notes could not be opened. Please reinstall the latest verified app build.")}
   else->AndroidView(modifier=Modifier.weight(1f).fillMaxWidth(),factory={ctx->WebView(ctx).apply{
    setBackgroundColor(AndroidColor.rgb(248,250,247))
    settings.apply{javaScriptEnabled=false;domStorageEnabled=false;allowFileAccess=true;allowContentAccess=false;allowFileAccessFromFileURLs=false;allowUniversalAccessFromFileURLs=false;builtInZoomControls=true;displayZoomControls=false;setSupportZoom(true);loadWithOverviewMode=true;useWideViewPort=true;defaultTextEncodingName="UTF-8"}
    overScrollMode=WebView.OVER_SCROLL_NEVER;webViewClient=WebViewClient();loadDataWithBaseURL("file:///android_asset/sample-notes/",html.value!!,"text/html","UTF-8",null)
   }},update={})
  }
  Surface(color=MaterialTheme.colorScheme.surface,tonalElevation=2.dp,shadowElevation=4.dp){Button(onClick=onOpenPremium,modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),contentPadding=PaddingValues(vertical=14.dp),colors=ButtonDefaults.buttonColors(containerColor=GlassTokens.accentTeal,contentColor=Color.White)){Text("Unlock the complete 14-unit syllabus")}}
 }
}