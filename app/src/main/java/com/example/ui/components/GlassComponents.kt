package com.example.ui.components
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import android.content.res.Configuration
import com.example.ui.theme.GlassTokens
data class GlassNavigationItem(val route:String,val label:String,val icon:ImageVector,val testTag:String)
@Composable fun GlassSurface(modifier:Modifier=Modifier,shape:Shape=GlassTokens.outerShape,content:@Composable BoxScope.()->Unit){
 val dark=MaterialTheme.colorScheme.background.luminance()<.45f
 val top=if(dark) Color(0xFF1B302D).copy(alpha=.94f) else Color.White.copy(alpha=.94f)
 val bottom=if(dark) Color(0xFF142320).copy(alpha=.90f) else Color(0xFFF3F8F5).copy(alpha=.91f)
 val line=if(dark) Color.White.copy(alpha=.20f) else Color.White.copy(alpha=.88f)
 Box(modifier.shadow(12.dp,shape,clip=false).clip(shape).background(Brush.verticalGradient(listOf(top,bottom))).border(1.dp,line,shape),content=content)
}
@Composable fun FloatingGlassNavBar(selectedRoute:String,destinations:List<GlassNavigationItem>,onNavigate:(String)->Unit,modifier:Modifier=Modifier){
 Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=16.dp,vertical=10.dp)){
  GlassSurface(Modifier.fillMaxWidth()){Row(Modifier.fillMaxWidth().padding(7.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
   destinations.forEach{d->val selected=selectedRoute==d.route
    val pill by animateColorAsState(if(selected) GlassTokens.accentTeal.copy(alpha=.13f) else Color.Transparent,spring(stiffness=520f,dampingRatio=.82f),label="nav-pill-${d.route}")
    Column(Modifier.weight(1f).clip(GlassTokens.innerShape).background(pill).clickable{onNavigate(d.route)}.testTag(d.testTag).padding(horizontal=4.dp,vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
     Icon(d.icon,contentDescription=d.label,tint=if(selected) GlassTokens.accentTealStrong else MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(21.dp))
     Text(d.label,style=MaterialTheme.typography.labelSmall,color=if(selected) GlassTokens.accentTealStrong else MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
   }
  }}
 }
}
@Composable fun ProgressiveGlassTopBar(title:String,subtitle:String?=null,onBack:()->Unit,actions:@Composable RowScope.()->Unit={},modifier:Modifier=Modifier){
 Row(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
  GlassSurface(Modifier.fillMaxWidth()){Row(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
   IconButton(onClick=onBack,modifier=Modifier.size(44.dp)){Icon(Icons.AutoMirrored.Filled.ArrowBack,contentDescription="Back")}
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(1.dp)){
    if(!subtitle.isNullOrBlank())Text(subtitle.uppercase(),style=MaterialTheme.typography.labelSmall,color=GlassTokens.accentTealStrong,maxLines=1,overflow=TextOverflow.Ellipsis)
    Text(title,style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.onSurface,maxLines=1,overflow=TextOverflow.Ellipsis)
   };actions()
  }}
 }
}
@Preview(name = "Glass — light academic", showBackground = true)
@Composable
private fun GlassLightPreview() {
    MaterialTheme(colorScheme = lightColorScheme()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ProgressiveGlassTopBar(title = "DNA Replication", subtitle = "Sample notes", onBack = {})
            GlassSurface(Modifier.fillMaxWidth()) {
                Text("Life Science Academy", modifier = Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Preview(name = "Glass — dark optional", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun GlassDarkPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ProgressiveGlassTopBar(title = "DNA Replication", subtitle = "Sample notes", onBack = {})
            GlassSurface(Modifier.fillMaxWidth()) {
                Text("Life Science Academy", modifier = Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
