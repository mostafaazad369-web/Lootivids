package com.looti.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val bg = Color(0xFF09070F)
private val surface = Color(0xFF191321)
private val purple = Color(0xFF9B5CFF)
private val muted = Color(0xFFB7AFC5)

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  setContent { LootiApp() }
 }
}

private data class Film(val title: String, val type: String, val year: String)
private val catalogue = listOf(
 Film("فراتر از تاریکی","فیلم","۲۰۲۶"),
 Film("آخرین ایستگاه","سریال","۲۰۲۵"),
 Film("مدار صفر","فیلم","۲۰۲۴")
)

@Composable
private fun LootiApp() {
 var tab by remember { mutableStateOf("خانه") }
 var search by remember { mutableStateOf("") }
 var selected by remember { mutableStateOf<Film?>(null) }
 MaterialTheme(colorScheme = darkColorScheme(primary=purple, background=bg, surface=surface)) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
   Scaffold(containerColor=bg, bottomBar={
    NavigationBar(containerColor=surface) {
     listOf("خانه" to Icons.Default.Home,"جستجو" to Icons.Default.Search,"کتابخانه" to Icons.Default.Bookmarks,"حساب" to Icons.Default.Person).forEach { (label,icon) ->
      NavigationBarItem(selected=tab==label,onClick={tab=label},icon={Icon(icon,null)},label={Text(label)})
     }
    }
   }) { padding ->
    Column(Modifier.fillMaxSize().padding(padding)) {
     Row(Modifier.fillMaxWidth().padding(20.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
      Column {
       Text("LOOTI",color=purple,fontSize=27.sp,fontWeight=FontWeight.Black,letterSpacing=3.sp)
       Text("دنیای تماشای تو",color=muted,fontSize=12.sp)
      }
      IconButton(onClick={tab="اعلان‌ها"}) { Icon(Icons.Default.NotificationsNone,null,tint=Color.White) }
     }
     if(tab=="جستجو") OutlinedTextField(value=search,onValueChange={search=it},modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp),placeholder={Text("نام فیلم یا سریال…")},singleLine=true)
     Column(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxWidth().padding(16.dp).height(220.dp).background(Brush.linearGradient(listOf(Color(0xFF51268A),surface,bg)),RoundedCornerShape(24.dp)).padding(22.dp)) {
       Column(Modifier.align(Alignment.CenterStart)) {
        Text("انتخاب ویژه لوتی",color=Color(0xFFD8BCFF))
        Text("قصه‌ای که\nفراموش نمی‌کنی",fontSize=28.sp,fontWeight=FontWeight.Bold,color=Color.White)
        Spacer(Modifier.height(12.dp))
        Button(onClick={selected=catalogue.first()}) { Icon(Icons.Default.PlayArrow,null); Text("تماشا") }
       }
       Icon(Icons.Default.Movie,null,Modifier.align(Alignment.CenterEnd).size(80.dp),tint=Color.White.copy(alpha=.15f))
      }
      listOf("تازه‌ها","پیشنهاد لوتی","فیلم و سریال").forEach { section ->
       Text(section,Modifier.padding(start=20.dp,top=12.dp,bottom=10.dp),fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White)
       LazyRow(contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        items(catalogue.filter { search.isBlank() || it.title.contains(search) }) { film ->
         Column(Modifier.width(140.dp).clickable { selected=film }) {
          Box(Modifier.fillMaxWidth().height(166.dp).background(Brush.linearGradient(listOf(Color(0xFF39234F),surface)),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center) {
           Icon(Icons.Default.Theaters,null,tint=purple,modifier=Modifier.size(46.dp))
          }
          Text(film.title,color=Color.White,fontWeight=FontWeight.SemiBold)
          Text(film.year+" • "+film.type,color=muted,fontSize=11.sp)
         }
        }
       }
      }
     }
    }
   }
   selected?.let { film ->
    AlertDialog(onDismissRequest={selected=null},title={Text(film.title)},text={Text("اتصال پخش آنلاین پس از پیکربندی منبع مجاز محتوا فعال می‌شود.")},confirmButton={TextButton(onClick={selected=null}){Text("باشه")}})
   }
  }
 }
}
