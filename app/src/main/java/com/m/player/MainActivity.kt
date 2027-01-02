@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.m.player

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.media.audiofx.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import com.m.player.data.AppData
import com.m.player.data.BackupCodec
import com.m.player.data.BackupDoc
import com.m.player.data.EqPresetDoc
import com.m.player.data.PlayCountDoc
import com.m.player.data.PlaylistDoc
import com.m.player.data.QueueDoc
import com.m.player.data.SongRef
import com.m.player.data.TagEngine
import com.m.player.data.TagOverrideDoc
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.m.player.auto.AutoLibrary
import com.m.player.data.AutoEqOnline
import com.m.player.widget.NowPlayingWidget
import com.m.player.data.LibraryStore
import com.m.player.data.LyricsMulti
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.m.player.data.ScanRepository
import com.m.player.data.SettingsStore
import com.m.player.image.Covers
import com.m.player.work.ScanWorker
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.LibraryResult
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.materialkolor.rememberDynamicColorScheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.sin

// Ripple kotak dimatikan: klik tetap sama, cuma flash persegi panjangnya
// yang dibuang. Penggantinya pressed-state halus (alpha+skala tipis) biar
// sentuhan tetap terasa merespons. label = nama untuk TalkBack pada
// kontrol ikon-saja; tanpa label, semantiknya seperti sebelumnya.
// Haptics satu pintu, pola YumaHaptics (MuwMix, GPL-3.0): semua getar
// lewat ViewCompat.performHapticFeedback(view, constant), jadi jenis dan
// kekuatannya sama di seluruh app dan pengaturan getar sistem tetap
// dihormati. enabled ikut toggle Haptics di Pengaturan (default nyala).
interface YumaHaptics{
 fun click()
 fun longPress()
 fun toggleOn()
 fun toggleOff()
 fun segmentTick()
 fun confirm()}
object NoOpYumaHaptics:YumaHaptics{
 override fun click()=Unit
 override fun longPress()=Unit
 override fun toggleOn()=Unit
 override fun toggleOff()=Unit
 override fun segmentTick()=Unit
 override fun confirm()=Unit}
class YumaHapticsImpl(private val host:View):YumaHaptics{
 // enabled dibaca ulang tiap panggilan supaya toggle Haptics langsung
 // berlaku tanpa membuat ulang objeknya.
 @Volatile var enabled:Boolean=true
 // Target getar: decorView Activity yang sudah attach. View Compose
 // sendiri bisa belum punya AttachInfo saat dipanggil, dan haptic dari
 // view tanpa AttachInfo ditolak diam-diam (return false).
 private fun target():View?{
  var c:android.content.Context?=host.context
  while(c!=null){
   val cur=c
   if(cur is android.app.Activity){
    val dv=cur.window?.decorView
    if(dv!=null&&dv.isAttachedToWindow)return dv
    break}
   c=(cur as? android.content.ContextWrapper)?.baseContext}
  return if(host.isAttachedToWindow)host else null}
 private fun perform(constant:Int){
  if(!enabled)return
  val v=target()?:return
  // Flag haptic view bisa mati karena theme/kelas induk; nyalakan dulu.
  if(!v.isHapticFeedbackEnabled)v.isHapticFeedbackEnabled=true
  try{
   if(ViewCompat.performHapticFeedback(v,constant))return
   v.performHapticFeedback(constant,HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
  }catch(e:Exception){}}
 override fun click()=perform(HapticFeedbackConstants.KEYBOARD_TAP)
 override fun longPress()=perform(HapticFeedbackConstants.LONG_PRESS)
 override fun toggleOn()=perform(HapticFeedbackConstants.TOGGLE_ON)
 override fun toggleOff()=perform(HapticFeedbackConstants.TOGGLE_OFF)
 // Android 14+ punya tick segmen sendiri; di bawahnya tick jam.
 override fun segmentTick()=if(Build.VERSION.SDK_INT>=34)
  perform(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK) else perform(HapticFeedbackConstants.CLOCK_TICK)
 override fun confirm()=perform(HapticFeedbackConstants.CONFIRM)}
val LocalYumaHaptics=androidx.compose.runtime.staticCompositionLocalOf<YumaHaptics>{NoOpYumaHaptics}
@Composable fun rememberYumaHaptics():YumaHaptics=LocalYumaHaptics.current
// Jenis getar per kontrol: klik biasa, tick segmen (chip/segmented/rel/
// slider), dan toggle untuk switch.
enum class YumaHaptic{Click,Segment,ToggleOn,ToggleOff,Confirm,LongPress}
@OptIn(ExperimentalFoundationApi::class)
@Composable fun Modifier.noRippleClick(enabled:Boolean=true,label:String?=null,
 haptic:YumaHaptic=YumaHaptic.Click,onLongClick:(()->Unit)?=null,onClick:()->Unit):Modifier{
 // YumaClickModifiers/YumaHaptics: press scale .97 tween 60ms, alpha .62,
 // getar halus pendek di semua ketukan: tombol ikon, play/pause,
 // next/prev, item drawer, baris lagu, chip/segmented, switch.
 val src=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}
 val pressed by src.collectIsPressedAsState()
 val haptics=LocalYumaHaptics.current
 val scale by animateFloatAsState(if(pressed&&enabled)0.97f else 1f,
  if(pressed)tween(60,easing=CubicBezierEasing(0.25f,0.1f,0.25f,1f))
  else spring(dampingRatio=0.65f,stiffness=420f),label="yumaPressScale")
 val tap={
  when(haptic){
   YumaHaptic.Click->haptics.click()
   YumaHaptic.Segment->haptics.segmentTick()
   YumaHaptic.ToggleOn->haptics.toggleOn()
   YumaHaptic.ToggleOff->haptics.toggleOff()
   YumaHaptic.Confirm->haptics.confirm()
   YumaHaptic.LongPress->haptics.longPress()}
  onClick()}
 val base=this.graphicsLayer{alpha=if(pressed&&enabled)0.62f else 1f
   scaleX=scale;scaleY=scale}
 return if(onLongClick==null)base.clickable(interactionSource=src,indication=null,
   enabled=enabled,onClickLabel=label,role=if(label!=null)Role.Button else null,onClick=tap)
  else base.combinedClickable(interactionSource=src,indication=null,enabled=enabled,
   onClickLabel=label,onLongClickLabel=label,role=if(label!=null)Role.Button else null,
   onLongClick={if(enabled){haptics.longPress();onLongClick()}},onClick=tap)}

// ---------- Model ----------
data class Song(val id:Long,val title:String,val artist:String,val album:String,val duration:Long,val uri:Uri,val path:String,val albumId:Long,val year:Int,val size:Long,val dateAdded:Long,val dateModified:Long=0,val plays:Int=0)
data class Playlist(val name:String,val ids:List<String>)
fun fmt(ms:Long):String{val s=(ms/1000).coerceAtLeast(0);return "%02d:%02d".format(s/60,s%60)}
fun fmtLong(ms:Long):String{val s=ms/1000;val h=s/3600;val m=(s%3600)/60;return if(h>0)"$h jam $m mnt" else "$m mnt ${s%60} dtk"}
fun fmtSize(b:Long):String=when{ b>=1_073_741_824->"%.2f GB".format(b/1073741824.0); b>=1_048_576->"%.1f MB".format(b/1048576.0); b>=1024->"${b/1024} KB"; else->"$b B"}
fun extOf(s:Song)=File(s.path).extension.lowercase().ifBlank{"?"}
fun bitrateKbps(s:Song):Long=if(s.duration>0)s.size*8/s.duration else 0 // approx: byte*8 / ms = kbps
fun isHQ(s:Song)=extOf(s) in setOf("flac","wav","alac","aiff","aif","dsf","dff","ape","wv")||bitrateKbps(s)>=320
fun accentFor(s:Song?):Color{if(s==null)return Color(0xFFE08A5A);val h=abs(((s.album)+(s.artist)).hashCode())%360;return Color.hsv(h.toFloat(),0.52f,0.88f)}
// Cover asli berlapis. Urutan jalur yang terbukti jalan duluan (thumbnail album),
// lalu thumbnail lagu, albumart stream, kolom ALBUM_ART, embedded retriever,
// APIC ID3 manual, PICTURE FLAC manual, gambar folder. Gagal sesaat tidak
// dikunci permanen: pemanggil retry berkala (lihat Cover).
fun decodeSampled(bytes:ByteArray,target:Int):android.graphics.Bitmap?{
 if(bytes.isEmpty())return null
 val o=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
 android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,o)
 if(o.outWidth<=0||o.outHeight<=0)return null
 var sample=1;while(sample<64&&o.outWidth/(sample*2)>=target&&o.outHeight/(sample*2)>=target)sample*=2
 val bmp=try{android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,
  android.graphics.BitmapFactory.Options().apply{inSampleSize=sample})}catch(e:Exception){null}?:return null
 val maxSide=maxOf(bmp.width,bmp.height)
 if(maxSide<=target)return bmp
 val scale=target.toFloat()/maxSide
 return try{val out=android.graphics.Bitmap.createScaledBitmap(bmp,(bmp.width*scale).toInt().coerceAtLeast(1),(bmp.height*scale).toInt().coerceAtLeast(1),true);if(out!==bmp)bmp.recycle();out}catch(e:Exception){bmp}
}
fun albumArtUri(s:Song):Uri?=if(s.albumId>0)ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"),s.albumId) else null
fun embeddedPicBytes(ctx:Context,s:Song):ByteArray?{
 // Negatif di-cache per lagu: scroll bolak-balik tidak mengulang
 // getEmbeddedPicture + baca file untuk lagu yang memang tanpa sampul.
 if(s.id in CoverCache.noEmbedded)return null
 val found=embeddedPicBytesRaw(ctx,s)
 if(found==null)CoverCache.noEmbedded.add(s.id)
 return found
}
fun embeddedPicBytesRaw(ctx:Context,s:Song):ByteArray?{
 var uriOk=false
 try{val r=MediaMetadataRetriever()
  r.setDataSource(ctx,s.uri);uriOk=true
  val pic=r.embeddedPicture;try{r.release()}catch(e:Exception){}
  if(pic!=null&&pic.isNotEmpty())return pic
 }catch(e:Exception){}
 // Jalur path hanya kalau URI gagal total; file sama, pic kosong di URI
 // berarti kosong juga di path (dulu getEmbeddedPicture gagal 2x per lagu).
 if(!uriOk&&s.path.isNotBlank())try{val r=MediaMetadataRetriever()
  r.setDataSource(s.path)
  val pic=r.embeddedPicture;try{r.release()}catch(e:Exception){}
  if(pic!=null&&pic.isNotEmpty())return pic
 }catch(e:Exception){}
 try{
  val bytes=ctx.contentResolver.openInputStream(s.uri)?.use{inp->
   // Intip header dulu: parse manual hanya ID3/FLAC, format lain
   // (M4A dll) sudah ditangani retriever, jangan baca 4MB percuma.
   val head=ByteArray(10);var hn=0
   while(hn<head.size){val r=inp.read(head,hn,head.size-hn);if(r<0)break;hn+=r}
   val isId3=hn>=3&&head[0]==0x49.toByte()&&head[1]==0x44.toByte()&&head[2]==0x33.toByte()
   val isFlac=hn>=4&&String(head,0,4,Charsets.ISO_8859_1)=="fLaC"
   if(!isId3&&!isFlac)return@use null
   val buf=ByteArray(4_000_000);head.copyInto(buf,0,0,hn);var n=hn
   while(n<buf.size){val r=inp.read(buf,n,buf.size-n);if(r<0)break;n+=r};buf.copyOf(n)}?:return null
  if(bytes.size>10&&bytes[0]==0x49.toByte()&&bytes[1]==0x44.toByte()&&bytes[2]==0x33.toByte()){
   val ver=bytes[3].toInt();var i=10
   val tagSize=((bytes[6].toInt()and 0x7f) shl 21)or((bytes[7].toInt()and 0x7f) shl 14)or((bytes[8].toInt()and 0x7f) shl 7)or(bytes[9].toInt()and 0x7f)
   val end=minOf(bytes.size,10+tagSize)
   while(i+10<=end){val id=String(bytes,i,4,Charsets.ISO_8859_1);if(id[0].code==0)break
    val sz=if(ver>=4)((bytes[i+4].toInt()and 0x7f) shl 21)or((bytes[i+5].toInt()and 0x7f) shl 14)or((bytes[i+6].toInt()and 0x7f) shl 7)or(bytes[i+7].toInt()and 0x7f)
     else((bytes[i+4].toInt()and 0xff) shl 24)or((bytes[i+5].toInt()and 0xff) shl 16)or((bytes[i+6].toInt()and 0xff) shl 8)or(bytes[i+7].toInt()and 0xff)
    if(sz<=0||i+10+sz>end)break
    if(id=="APIC"&&sz>4){
     val enc=bytes[i+10].toInt();var j=i+11
     while(j<i+10+sz&&bytes[j]!=0.toByte())j++;j++
     j++
     if(enc==1||enc==2){while(j+1<i+10+sz&&!(bytes[j]==0.toByte()&&bytes[j+1]==0.toByte()))j+=2;j+=2}
     else{while(j<i+10+sz&&bytes[j]!=0.toByte())j++;j++}
     if(j<i+10+sz)return bytes.copyOfRange(j,i+10+sz)
    }
    i+=10+sz}
  }
  if(bytes.size>8&&String(bytes,0,4,Charsets.ISO_8859_1)=="fLaC"){
   var i=4
   while(i+4<=bytes.size){
    val last=bytes[i].toInt()and 0x80!=0;val type=bytes[i].toInt()and 0x7f
    val len=((bytes[i+1].toInt()and 0xff) shl 16)or((bytes[i+2].toInt()and 0xff) shl 8)or(bytes[i+3].toInt()and 0xff)
    if(len<0||i+4+len>bytes.size)break
    if(type==6&&len>32){
     var j=i+4
     fun u32():Int{val v=((bytes[j].toInt()and 0xff) shl 24)or((bytes[j+1].toInt()and 0xff) shl 16)or((bytes[j+2].toInt()and 0xff) shl 8)or(bytes[j+3].toInt()and 0xff);j+=4;return v}
     u32();val mimeLen=u32();j+=mimeLen;val descLen=u32();j+=descLen;j+=16
     val dataLen=u32()
     if(dataLen>0&&j+dataLen<=i+4+len)return bytes.copyOfRange(j,j+dataLen)
    }
    i+=4+len;if(last)break
   }
  }
 }catch(e:Exception){}
 return null
}
fun coverBitmap(ctx:Context,s:Song,target:Int=384):android.graphics.Bitmap?{
 val t=target.coerceIn(128,1200)
 // Layar putar/album besar: embedded resolusi asli dulu, thumbnail kecil
 // MediaStore yang di-upscale = sampul pecah (keluhan Bos).
 if(t>400)embeddedPicBytes(ctx,s)?.let{decodeSampled(it,t)?.let{b->return b}}
 if(Build.VERSION.SDK_INT>=29){
  val albumUri=if(s.albumId>0)ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI,s.albumId) else null
  for(u in listOfNotNull(albumUri,s.uri)){
   try{val b=ctx.contentResolver.loadThumbnail(u,android.util.Size(t,t),null)
    if(b!=null&&b.width>1&&b.height>1&&(t<=400||b.width>=t/2))return b}catch(e:Exception){}
  }
 }
 albumArtUri(s)?.let{u->
  val b=try{ctx.contentResolver.openInputStream(u)?.use{decodeSampled(it.readBytes(),t)}}
   catch(e:Exception){null}
  if(b!=null)return b}
 if(s.albumId>0)try{
  ctx.contentResolver.query(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI,
   arrayOf(MediaStore.Audio.Albums.ALBUM_ART),MediaStore.Audio.Albums._ID+"=?",
   arrayOf(s.albumId.toString()),null)?.use{c->
   if(c.moveToFirst())c.getString(0)?.takeIf{it.isNotBlank()}?.let{path->
    val f=File(path);if(f.isFile)decodeSampled(f.readBytes(),t)?.let{b->return b}}}
 }catch(e:Exception){}
 embeddedPicBytes(ctx,s)?.let{decodeSampled(it,t)?.let{b->return b}}
 try{val dir=File(s.path).parentFile
  if(dir!=null)for(n in listOf("cover","folder","front","album","Cover","Folder","Front","Album","artwork","Artwork"))
   for(e in listOf("jpg","jpeg","png","webp")){
    val f=File(dir,"$n.$e");if(f.isFile){decodeSampled(f.readBytes(),t)?.let{return it}}
   }
 }catch(e:Exception){}
 return null
}
fun coverBucket(px:Int)=when{px<=220->192;px<=640->384;else->1024}
fun coverKey(s:Song,px:Int=192)=(if(s.albumId>0)"a${s.albumId}" else "s${s.id}")+"-${coverBucket(px)}"
fun vibrantOf(bmp:android.graphics.Bitmap):Color?{
 // PlayerColorExtractor/ColorRoles Yuma: sampel sampul kecil, hue dominan,
 // saturasi/terang dinormalisasi; skema tonal tetap MaterialKolor Mplayer.
 val small=try{android.graphics.Bitmap.createScaledBitmap(bmp,96,96,true)}catch(e:Exception){bmp}
 val bins=FloatArray(36);val sumR=FloatArray(36);val sumG=FloatArray(36);val sumB=FloatArray(36)
 var grayW=0f;var grayR=0f;var grayG=0f;var grayB=0f
 val hsv=FloatArray(3)
 for(y in 0 until small.height)for(x in 0 until small.width){
  val px=small.getPixel(x,y);val a=android.graphics.Color.alpha(px);if(a<200)continue
  val r=android.graphics.Color.red(px);val g=android.graphics.Color.green(px);val b=android.graphics.Color.blue(px)
  android.graphics.Color.RGBToHSV(r,g,b,hsv)
  val sat=hsv[1];val v=hsv[2]
  // Kuning/terang pekat jangan dibuang: cover dominan kuning (mis. Lions) dulu
  // kalah dari pink karena v>0.98 di-skip. Bobot rumus di bawah sudah
  // menurunkannya; putih murni sat rendah masuk ember abu, bukan hue.
  if(v<0.08f)continue
  if(sat<0.18f){val w=0.25f;grayW+=w;grayR+=r*w;grayG+=g*w;grayB+=b*w;continue}
  val bin=((hsv[0]/10f).toInt()).coerceIn(0,35)
  // bobot: jenuh + terang sedang paling mewakili sampul
  val w=(0.35f+sat)*(1f-abs(v-0.62f))
  bins[bin]+=w;sumR[bin]+=r*w;sumG[bin]+=g*w;sumB[bin]+=b*w
 }
 var best=-1;var bestW=0f
 for(i in bins.indices)if(bins[i]>bestW){bestW=bins[i];best=i}
 if(best<0||bestW<=0f){
  if(grayW<=0f)return null
  val gr=(grayR/grayW).toInt();val gg=(grayG/grayW).toInt();val gb=(grayB/grayW).toInt();android.graphics.Color.RGBToHSV(gr,gg,gb,hsv);return Color.hsv(hsv[0],hsv[1].coerceIn(0.35f,0.85f),hsv[2].coerceIn(0.62f,0.92f))
 }
 val r=(sumR[best]/bestW).toInt().coerceIn(0,255);val g=(sumG[best]/bestW).toInt().coerceIn(0,255);val b=(sumB[best]/bestW).toInt().coerceIn(0,255)
 android.graphics.Color.RGBToHSV(r,g,b,hsv)
 // normalisasi agar terbaca di tema gelap/terang, hue tetap dari sampul
 return Color.hsv(hsv[0],hsv[1].coerceIn(0.45f,0.85f),hsv[2].coerceIn(0.62f,0.92f))
}
// Aksen dinamis tetap dihitung dari piksel sampul, tapi sampulnya diambil
// lewat Coil supaya tidak decode ulang di luar cache.
suspend fun extractCoverAccent(ctx:Context,s:Song):Color?=Covers.bitmap(ctx,s,192)?.let{vibrantOf(it)}
// 16 aksen titik bulat jarak hue jauh, grid 8x2: shade mirip dibuang.
val accentChoices=listOf(
 "Merah" to Color(0xFFEF4444),"Pink" to Color(0xFFEC4899),"Magenta" to Color(0xFFD946EF),
 "Ungu" to Color(0xFF8B5CF6),"Indigo" to Color(0xFF6366F1),"Biru" to Color(0xFF3B82F6),
 "Cyan" to Color(0xFF06B6D4),"Toska" to Color(0xFF14B8A6),
 "Hijau" to Color(0xFF22C55E),"Lime" to Color(0xFF84CC16),"Kuning" to Color(0xFFEAB308),
 "Oranye" to Color(0xFFE08A5A),"Peach" to Color(0xFFFFB59E),"Karamel" to Color(0xFFC68B59),
 "Abu" to Color(0xFF94A3B8),"Putih" to Color(0xFFEDEDEA))

fun tr(lang:String,key:String):String{
 val en=lang=="en"||(lang=="system"&&!java.util.Locale.getDefault().language.startsWith("id"))
 if(!en)return when(key){
  "songs"->"Lagu";"albums"->"Album";"artists"->"Artis";"folders"->"Folder";"playlists"->"Daftar Putar";"scan"->"Sumber Media";"scanDrawer"->"Pindai Musik";"aurora"->"Engine";"settings"->"Pengaturan"
  "search"->"Cari lagu, artis, album…";"sort"->"Urutkan";"queue"->"Antrean Putar";"now"->"Sedang Diputar";"sound"->"Suara";"display"->"Tampilan";"playback"->"Pemutaran";"data"->"Data"
  "playAll"->"Putar Semua";"shuffleAll"->"Acak";else->key}
 return when(key){
  "songs"->"Songs";"albums"->"Albums";"artists"->"Artists";"folders"->"Folders";"playlists"->"Playlists";"scan"->"Media Source";"scanDrawer"->"Scan Music";"aurora"->"Engine";"settings"->"Settings"
  "search"->"Search songs, artists, albums…";"sort"->"Sort";"queue"->"Play Queue";"now"->"Now Playing";"sound"->"Sound";"display"->"Display";"playback"->"Playback";"data"->"Data"
  "playAll"->"Play All";"shuffleAll"->"Shuffle";else->key}
}
val sortOptions=listOf(
 "title_asc" to "Judul","title_desc" to "Judul Z–A","filename" to "Nama Berkas",
 "size_desc" to "Ukuran","plays" to "Sering Diputar","duration_asc" to "Terpendek",
 "duration_desc" to "Terpanjang","newest" to "Terbaru","oldest" to "Terlama")
fun sortLabel(id:String)=sortOptions.firstOrNull{it.first==id}?.second?:"Judul"
fun sortedSongs(list:List<Song>,sort:String):List<Song> = when(sort){
 "title_desc"->list.sortedByDescending{it.title.lowercase()}
 "artist"->list.sortedWith(compareBy({it.artist.lowercase()},{it.album.lowercase()},{it.title.lowercase()}))
 "album"->list.sortedWith(compareBy({it.album.lowercase()},{it.title.lowercase()}))
 "duration_asc"->list.sortedBy{it.duration}
 "duration_desc"->list.sortedByDescending{it.duration}
 "newest"->list.sortedByDescending{it.dateAdded}
 "oldest"->list.sortedBy{it.dateAdded}
 "year_desc"->list.sortedWith(compareByDescending<Song>{it.year}.thenBy{it.title.lowercase()})
 "size_desc"->list.sortedByDescending{it.size}
 "size_asc"->list.sortedBy{it.size}
 "filename"->list.sortedBy{File(it.path).name.lowercase()}
 "folder"->list.sortedWith(compareBy({(File(it.path).parent?:"").lowercase()},{it.title.lowercase()}))
 "artist_album"->list.sortedWith(compareBy({it.artist.lowercase()},{it.album.lowercase()},{it.title.lowercase()}))
 "album_artist"->list.sortedWith(compareBy({it.album.lowercase()},{it.artist.lowercase()},{it.title.lowercase()}))
 "plays"->list.sortedByDescending{it.plays}
 "modified_desc"->list.sortedByDescending{it.dateModified}
 "modified_asc"->list.sortedBy{it.dateModified}
 "kustom"->list
 else->list.sortedBy{it.title.lowercase()}
}

// ---------- Settings ----------
@kotlinx.serialization.Serializable
data class Settings(
 val themeMode:String="dark",val dynAccent:Boolean=true,val accentSource:String="cover",val accentName:String="Oranye",
 val accentSeed:Int=0xFFE08A5A.toInt(),val materialBlur:Boolean=true,
 val showCover:Boolean=true,val showFileName:Boolean=false,val showNext:Boolean=false,val gestures:Boolean=true,
 val gridCols:Int=4,val sort:String="kustom",val minDurSec:Int=0,val lang:String="id",
 val eqOn:Boolean=true,val eqBands:Int=10,val eqGains:List<Float> = List(10){0f},val presetName:String="Rata",
 val preamp:Float=0f,val bass:Float=0f,val virt:Float=0f,val reverbPreset:Int=-1,
 val loudnessDb:Float=0f,val limiter:Boolean=false,val bitPerfect:Boolean=false,
 val automix:Boolean=true,val crossfadeSec:Float=6f,
 val gapless:Boolean=true,val fade:Boolean=false,val autoplay:Boolean=false,
 val repeat:Int=0,val shuffle:Boolean=false,
 val fontScale:Float=1f,val lyricsOn:Boolean=true,val keepScreen:Boolean=false,
 val albumSort:String="title",val artistSort:String="title",val miniClassic:Boolean=false,
 val convMix:Float=30f,val convName:String="",val replayGain:Boolean=true,val rgMode:String="track",
 val immersion:Boolean=false,val dlna:Boolean=false,val lyricDesktop:Boolean=false,
 val auroraQuality:String="Seimbang",val compressor:Boolean=false,val reverbV3:Boolean=false,
 val eqSystem:Boolean=false,val dspSpeed:Float=1f,val usbExclusive:Boolean=false,
 val dacControl:Boolean=true,val revSize:Float=40f,val revTime:Float=1.8f,
 val scanMedia:Boolean=true,val waveOn:Boolean=false ,val garamEngine:Boolean=false,val engineTone:Boolean=false,val viper:Boolean=false,val viperFir:String="studio",val systemWide:Boolean=false,val smartBassLevel:Float=50f,val smartDynamicBass:Boolean=false,val experimental:Boolean=false,
 val autoEqOn:Boolean=false,val haptics:Boolean=true,
 // Background utama aplikasi (layar daftar dan pengaturan), bukan
 // background pemutar. Gelap = perilaku lama tanpa ambient.
 val bgUtama:String="Gelap",val dotDark:Int=70,val galeriPath:String="",val galeriBlur:Int=35,val basoCount:Int=3)
// Nilai dari cadangan tidak dipercaya mentah: rentang yang sama dengan
// settingsFromJson dipakai lagi supaya cadangan lama/rusak tidak
// menghasilkan pengaturan mustahil.
fun Settings.sanitized():Settings{
 val b=eqBands.let{if(it in listOf(10,15,31))it else 10}
 return copy(
  eqBands=b,eqGains=resample(eqGains,b),engineTone=engineTone&&(experimental||!eqOn),viperFir=viperFir.takeIf{it in listOf("studio","hall","club","vocal")}?:"studio",
  gridCols=gridCols.coerceIn(2,4),crossfadeSec=crossfadeSec.coerceIn(2f,12f),
  fontScale=fontScale.coerceIn(0.7f,1.6f),repeat=repeat.takeIf{it in listOf(0,1,2)}?:0,
  rgMode=if(rgMode=="album")"album" else "track",
  accentSource=accentSource.takeIf{it=="cover"||it=="system"||it=="manual"}?:"cover",
  bgUtama=(if(bgUtama=="DotGrid")"Sarang" else bgUtama).takeIf{it=="Galeri"||it=="Sarang"||it=="Baso"}?:"Gelap",dotDark=dotDark.coerceIn(2,100),galeriBlur=galeriBlur.coerceIn(0,100),basoCount=basoCount.coerceIn(1,5))
}
// Pengaturan sekarang disimpan di DataStore (SettingsStore). Fungsi lama
// di bawah tetap utuh sebagai pembaca migrasi sekali jalan untuk instal
// yang belum punya DataStore.
fun loadSettings(p:SharedPreferences):Settings = SettingsStore.load(p)
fun saveSettings(p:SharedPreferences,s:Settings){SettingsStore.save(p,s)}
fun loadSettingsLegacy(p:SharedPreferences):Settings{
 val bands=p.getInt("eqBands",10).let{if(it in listOf(10,15,31))it else 10}
 // Migrasi 11.16: EQ manual dan Preset saling eksklusif otomatis.
 // Setting lama dengan preset perangkat terpilih = Preset hidup,
 // EQ manual mati (kasus Surat: HD 600 terpilih tapi Equalizer OFF
 // membuat Preset tidak pernah jalan di Garam).
 val presetSaved=p.getString("preset","Rata")!!
 var autoEqSaved=if(p.contains("autoEq"))p.getBoolean("autoEq",false)
  else presetSaved in devicePresetNames
 // Migrasi sekali 11.17: keadaan screenshot Surat (preset perangkat
 // terpilih tapi EQ manual + Preset dua-duanya mati, migrasi 11.16
 // tidak terlihat bekerja) -> Preset dihidupkan sekali. Flag mencegah
 // penghidupan ulang bila pengguna memang mematikannya sesudah ini.
 if(!p.contains("autoEqMig1117")){
  if(presetSaved in devicePresetNames&&!autoEqSaved&&!p.getBoolean("eq",true))autoEqSaved=true
  p.edit().putBoolean("autoEqMig1117",true).apply()}
 val gains=(p.getString("eqGains","")?:"").split(",").mapNotNull{it.toFloatOrNull()}
 return Settings(
  themeMode=p.getString("themeMode","dark")!!,
  dynAccent=p.getBoolean("dyn",true),
  accentSource=p.getString("accentSource","")!!.takeIf{it=="cover"||it=="system"||it=="manual"}
   ?:if(p.getBoolean("dyn",true))"cover" else "manual",
  accentName=p.getString("accentName","Oranye")!!,
  // Seed Material You manual; setting lama bermigrasi dari titik warna terpilih.
  accentSeed=p.getInt("accentSeed",
   (accentChoices.firstOrNull{it.first==p.getString("accentName","Oranye")}?.second
    ?:Color(0xFFE08A5A)).toArgb()),
  materialBlur=p.getBoolean("materialPemburaman",true),showCover=p.getBoolean("showCover",true),showFileName=p.getBoolean("showFileName",false),showNext=p.getBoolean("showNext",false),
  gestures=p.getBoolean("gestures",true),gridCols=p.getInt("gridCols",4).coerceIn(2,4),
  sort=p.getString("sort","title_asc")!!.let{if(sortOptions.any{o->o.first==it})it else "title_asc"},
  minDurSec=p.getInt("minDurSec",0),lang=p.getString("lang","id")!!,
  eqOn=if(autoEqSaved)false else p.getBoolean("eq",true),eqBands=bands,
  eqGains=resample(if(gains.isEmpty())List(bands){0f} else gains,bands),
  presetName=presetSaved,preamp=p.getFloat("preamp",0f),
  bass=p.getFloat("bass",0f),virt=p.getFloat("virt",0f),reverbPreset=p.getInt("reverbPreset",if(p.getBoolean("reverb",false))PresetReverb.PRESET_LARGEHALL.toInt() else -1),
  loudnessDb=p.getFloat("loudnessDb",0f),limiter=p.getBoolean("limiter",false),
  bitPerfect=p.getBoolean("bitperfect",false),automix=p.getBoolean("automix",true),
  crossfadeSec=p.getFloat("crossfade",6f),gapless=p.getBoolean("gapless",true),
  fade=p.getBoolean("fade",false),autoplay=p.getBoolean("autoplay",false),
  repeat=p.getInt("repeat",0),shuffle=p.getBoolean("shuffle",false),
  fontScale=p.getFloat("fontScale",1f),lyricsOn=p.getBoolean("lyricsOn",true),
  keepScreen=p.getBoolean("keepScreen",false),albumSort=p.getString("albumSort","title")!!,
  artistSort=p.getString("artistSort","title")!!,miniClassic=p.getBoolean("miniClassic",false),
  convMix=p.getFloat("convMix",30f),convName=p.getString("convName","")!!,
  replayGain=p.getBoolean("replayGain",true),rgMode=p.getString("rgMode","track")!!.let{if(it=="album")it else "track"},
  immersion=p.getBoolean("immersion",false),dlna=p.getBoolean("dlna",false),
  lyricDesktop=p.getBoolean("lyricDesktop",false),
  auroraQuality=p.getString("auroraQuality","Seimbang")!!,
  compressor=p.getBoolean("compressor",false),reverbV3=p.getBoolean("reverbV3",false),
  eqSystem=p.getBoolean("eqSystem",false),dspSpeed=p.getFloat("dspSpeed",1f),
  usbExclusive=p.getBoolean("usbExclusive",false),dacControl=p.getBoolean("dacControl",true),
  revSize=p.getFloat("revSize",40f),revTime=p.getFloat("revTime",1.8f),
  scanMedia=p.getBoolean("scanMedia",true),waveOn=p.getBoolean("waveOn",false),
   garamEngine=p.getBoolean("garamEngine",false),engineTone=p.getBoolean("engineTone",false),viper=p.getBoolean("viper",false),viperFir=p.getString("viperFir","studio")!!,systemWide=p.getBoolean("systemWide",false),smartBassLevel=p.getFloat("smartBassLevel",50f),smartDynamicBass=p.getBoolean("smartDynamicBass",false),experimental=p.getBoolean("experimental",false),
  autoEqOn=autoEqSaved,haptics=p.getBoolean("haptics",true))
}
fun saveSettingsLegacyMirror(p:SharedPreferences,s:Settings){
 p.edit().putString("themeMode",s.themeMode).putBoolean("dark",s.themeMode=="dark")
  .putBoolean("dyn",s.accentSource=="cover").putString("accentSource",s.accentSource).putString("accentName",s.accentName)
  .putInt("accentSeed",s.accentSeed).putBoolean("materialPemburaman",s.materialBlur)
  .putBoolean("haptics",s.haptics)
  .putBoolean("showCover",s.showCover).putBoolean("showFileName",s.showFileName).putBoolean("showNext",s.showNext)
  .putBoolean("gestures",s.gestures).putInt("gridCols",s.gridCols).putString("sort",s.sort)
  .putInt("minDurSec",s.minDurSec).putString("lang",s.lang)
  .putBoolean("eq",s.eqOn).putInt("eqBands",s.eqBands)
  .putString("eqGains",s.eqGains.joinToString(",")).putString("preset",s.presetName)
  .putFloat("preamp",s.preamp).putFloat("bass",s.bass).putFloat("virt",s.virt)
  .putInt("reverbPreset",s.reverbPreset).putFloat("loudnessDb",s.loudnessDb)
  .putBoolean("limiter",s.limiter).putBoolean("bitperfect",s.bitPerfect)
  .putBoolean("automix",s.automix).putFloat("crossfade",s.crossfadeSec)
  .putBoolean("gapless",s.gapless).putBoolean("fade",s.fade).putBoolean("autoplay",s.autoplay)
  .putInt("repeat",s.repeat).putBoolean("shuffle",s.shuffle)
  .putFloat("fontScale",s.fontScale).putBoolean("lyricsOn",s.lyricsOn)
  .putBoolean("keepScreen",s.keepScreen).putString("albumSort",s.albumSort)
  .putString("artistSort",s.artistSort).putBoolean("miniClassic",s.miniClassic)
  .putFloat("convMix",s.convMix).putString("convName",s.convName)
  .putBoolean("replayGain",s.replayGain).putString("rgMode",s.rgMode)
  .putBoolean("immersion",s.immersion).putBoolean("dlna",s.dlna)
  .putBoolean("lyricDesktop",s.lyricDesktop).putString("auroraQuality",s.auroraQuality)
  .putBoolean("compressor",s.compressor).putBoolean("reverbV3",s.reverbV3)
  .putBoolean("eqSystem",s.eqSystem).putFloat("dspSpeed",s.dspSpeed)
  .putBoolean("usbExclusive",s.usbExclusive).putBoolean("dacControl",s.dacControl)
  .putFloat("revSize",s.revSize).putFloat("revTime",s.revTime)
  .putBoolean("scanMedia",s.scanMedia).putBoolean("waveOn",s.waveOn) .putBoolean("garamEngine",s.garamEngine).putBoolean("engineTone",s.engineTone).putBoolean("viper",s.viper).putString("viperFir",s.viperFir).putBoolean("systemWide",s.systemWide).putFloat("smartBassLevel",s.smartBassLevel).putBoolean("smartDynamicBass",s.smartDynamicBass).putBoolean("experimental",s.experimental)
  .putBoolean("autoEq",s.autoEqOn).apply()
}
fun resample(gains:List<Float>,n:Int):List<Float>{
 if(gains.isEmpty())return List(n){0f};if(n<=1)return listOf(gains.first())
 return (0 until n).map{i->val pos=i.toFloat()*(gains.size-1)/(n-1);val lo=pos.toInt().coerceIn(0,gains.size-1);val hi=(lo+1).coerceAtMost(gains.size-1);val f=pos-lo;gains[lo]*(1-f)+gains[hi]*f}
}
val eqPresets=listOf(
 "Rata" to listOf(0f,0f,0f,0f,0f),
 "Bass" to listOf(6f,4f,0f,-1f,0f),
 "Vokal" to listOf(-2f,-1f,3f,4f,1f),
 "Hangat" to listOf(4f,3f,1f,0f,-2f),
 "Cerah" to listOf(-1f,0f,1f,3f,6f))
val eqFreqLabels=mapOf(
 10 to listOf("31 Hz","62 Hz","125 Hz","250 Hz","500 Hz","1 kHz","2 kHz","4 kHz","8 kHz","16 kHz"),
 15 to listOf("25 Hz","40 Hz","63 Hz","100 Hz","160 Hz","250 Hz","400 Hz","630 Hz","1 kHz","1,60 kHz","2,50 kHz","4 kHz","6,30 kHz","10 kHz","16 kHz"),
 31 to listOf("20 Hz","25 Hz","31 Hz","40 Hz","50 Hz","63 Hz","80 Hz","100 Hz","125 Hz","160 Hz","200 Hz","250 Hz","315 Hz","400 Hz","500 Hz","630 Hz","800 Hz","1 kHz","1,25 kHz","1,60 kHz","2 kHz","2,50 kHz","3,15 kHz","4 kHz","5 kHz","6,30 kHz","8 kHz","10 kHz","12,5 kHz","16 kHz","20 kHz"))
fun qualityOf(s:Song):String{
 val lossless=extOf(s) in setOf("flac","wav","alac","aiff","aif","dsf","dff","ape","wv")
 return when{lossless&&bitrateKbps(s)>1000->"Hi-Res";lossless||bitrateKbps(s)>=320->"HQ"
  bitrateKbps(s)>=128->"SQ";else->"Lainnya"}}

// ---------- Playlist / hidden storage ----------
// Daftar putar sekarang di Room (LibraryStore). Param prefs dipertahankan
// supaya pemanggil lama tidak perlu diubah.
fun loadPlaylists(p:SharedPreferences):List<Playlist> = LibraryStore.playlists(p)
fun storePlaylists(p:SharedPreferences,list:List<Playlist>){LibraryStore.savePlaylists(list)}
@Suppress("unused")
fun storePlaylistsLegacyJson(p:SharedPreferences,list:List<Playlist>){
 val a=JSONArray();list.forEach{pl->val ids=JSONArray();pl.ids.forEach{ids.put(it)};a.put(JSONObject().put("name",pl.name).put("ids",ids))}
 p.edit().putString("playlists",a.toString()).apply()
}

// ---------- Audio FX (persisten, tidak mati saat keluar Pengaturan) ----------
object AudioFx{
 private var eq:Equalizer?=null;private var bb:BassBoost?=null;private var vt:Virtualizer?=null
 private var rev:PresetReverb?=null;private var loud:LoudnessEnhancer?=null
 private var sessionId=0
 var deviceBands by mutableStateOf(0)
 var bandFreqs by mutableStateOf<List<Int>>(emptyList()) // Hz
 var devicePresets by mutableStateOf<List<String>>(emptyList())
 private fun releaseAll(){listOf(eq,bb,vt,rev,loud).forEach{try{it?.release()}catch(e:Exception){}};eq=null;bb=null;vt=null;rev=null;loud=null}
 private var lastPlayer:ExoPlayer?=null;private var lastSettings:Settings?=null;private var lastCtx:Context?=null;private var lastGaram=false;private var bypass=false
fun setBypass(b:Boolean){bypass=b;val p=lastPlayer?:return;val s=lastSettings?:return;apply(p,s,lastCtx,lastGaram)}
fun apply(player:ExoPlayer,s0:Settings,ctx:Context?=null,garamActive:Boolean=false){lastPlayer=player;lastSettings=s0;lastCtx=ctx;lastGaram=garamActive;val s=if(bypass)s0.copy(eqOn=false,autoEqOn=false,smartDynamicBass=false,bass=0f,virt=0f,reverbPreset=-1,loudnessDb=0f,preamp=0f)else s0
  val sid=player.audioSessionId;if(sid==0)return
  try{
   if(sid!=sessionId){
    releaseAll();sessionId=sid
    eq=try{Equalizer(0,sid)}catch(e:Exception){null};bb=try{BassBoost(0,sid)}catch(e:Exception){null};vt=try{Virtualizer(0,sid)}catch(e:Exception){null};rev=try{PresetReverb(0,0)}catch(e:Exception){null};loud=try{LoudnessEnhancer(sid)}catch(e:Exception){null}
    eq?.let{e->deviceBands=e.numberOfBands.toInt()
     bandFreqs=(0 until deviceBands).map{e.getCenterFreq(it.toShort())/1000}
     devicePresets=(0 until e.numberOfPresets.toInt()).map{e.getPresetName(it.toShort())}}
   }
   // Satu rantai DSP berkuasa: Garam aktif = semua efek Android dan
   // DSP Rust sisipan di cermin Mplay dimatikan (tidak terdengar,
   // hanya boros CPU + risiko efek aux global + lompatan failover).
   if(garamActive){
    listOf(eq,bb,vt,rev,loud).forEach{try{it?.enabled=false}catch(e:Exception){}}
    try{player.setAuxEffectInfo(AuxEffectInfo(0,0f))}catch(e:Exception){}
     return}
   val dsp=!s.bitPerfect
   // Kurva efektif: Preset hidup = kurva Preset asli dari aset,
   // EQ manual hidup = eqGains. Keduanya tidak pernah bersamaan.
   val autoCurve=if(s.autoEqOn&&ctx!=null)Garam.autoEqCurve(ctx,s.presetName) else null
   val effGains=autoCurve?.second?:s.eqGains
    
   eq?.let{e->
    e.enabled=dsp&& (s.eqOn||s.autoEqOn)
    if(e.enabled){
     val range=e.bandLevelRange;val gains=resample(effGains,deviceBands.coerceAtLeast(1))
     // Pembatas puncak: bila gain tertinggi (band+preamp, plus loudness/bass
     // sebagai perkiraan) melewati 0 dB, semua band diturunkan sebesar
     // kelebihannya supaya puncak tidak clipping. Bukan sekadar clamp.
     val peak=(0 until deviceBands).maxOfOrNull{(if(s.eqOn||s.autoEqOn)gains.getOrElse(it){0f} else 0f)+s.preamp}?:0f
     val headroom=if(s.limiter)(peak+s.loudnessDb+s.bass/20f).coerceAtLeast(0f) else 0f
     for(b in 0 until deviceBands){
      var g=(if(s.eqOn||s.autoEqOn)gains.getOrElse(b){0f} else 0f)+s.preamp-headroom
      e.setBandLevel(b.toShort(),(g*100).toInt().coerceIn(range[0].toInt(),range[1].toInt()).toShort())
     }
    }
   }
   bb?.let{it.enabled=dsp&&s.bass>0f;if(it.enabled)it.setStrength((s.bass*10).toInt().coerceIn(0,1000).toShort())}
   vt?.let{it.enabled=dsp&&s.virt>0f;if(it.enabled)it.setStrength((s.virt*10).toInt().coerceIn(0,1000).toShort())}
   rev?.let{it.enabled=dsp&&s.reverbPreset>=0;if(it.enabled)it.preset=s.reverbPreset.toShort()}
   try{player.setAuxEffectInfo(AuxEffectInfo(rev?.id?:0,if(dsp&&s.reverbPreset>=0)(if(s.convName.isNotBlank())s.convMix/100f else 1f) else 0f))}catch(e:Exception){}
   loud?.let{it.enabled=dsp&&s.loudnessDb>0f;if(it.enabled)it.setTargetGain((s.loudnessDb*100).toInt().coerceIn(0,1000))}
  }catch(e:Exception){}
 }
 fun readDevicePreset(index:Int,displayBands:Int):List<Float>?{
  val e=eq?:return null
  return try{e.usePreset(index.toShort())
   val levels=(0 until deviceBands).map{e.getBandLevel(it.toShort())/100f}
   resample(levels,displayBands)}catch(ex:Exception){null}
 }
}

// ---------- ReplayGain asli: baca tag file, bukan loudness rata ----------
// Tag dicari di kepala+ekor file (FLAC/OGG/Opus Vorbis comment, MP3 ID3v2
// TXXX, M4A iTunes atom) tanpa library tambahan. Nilai dB apa adanya dari
// tag; R128 (Opus) dikonversi: dB = nilai/256 + 5 (referensi -23 ke -18 LUFS).
data class RgTag(val trackDb:Float?,val albumDb:Float?)
object ReplayGainState{
 var songId by mutableStateOf(-1L)
 var tag by mutableStateOf<RgTag?>(null)
 private val cache=mutableMapOf<Long,RgTag?>()
 fun cached(id:Long):RgTag? = if(cache.containsKey(id))cache[id] else null
 fun has(id:Long)=cache.containsKey(id)
 fun put(id:Long,t:RgTag?){cache[id]=t;if(cache.size>500)cache.remove(cache.keys.first())}
 fun chosenDb(mode:String):Float?{
  val t=tag?:return null
  return if(mode=="album")t.albumDb?:t.trackDb else t.trackDb?:t.albumDb
 }
 // Faktor volume player: gain negatif meredam, gain positif dibatasi 1
 // (player.volume tidak bisa di atas 1; tidak diklaim terangkat penuh).
 fun factor(enabled:Boolean,bitPerfect:Boolean,mode:String):Float{
  if(!enabled||bitPerfect)return 1f
  val db=chosenDb(mode)?:return 1f
  return Math.pow(10.0,db.coerceIn(-24f,24f)/20.0).toFloat().coerceAtMost(1f)
 }
}
fun parseReplayGain(bytes:ByteArray):RgTag?{
 // Buang NUL supaya nilai UTF-16 ID3v2 ikut terbaca sebagai teks biasa.
 val text=String(bytes,Charsets.ISO_8859_1).replace("\u0000","")
 fun db(key:String):Float?{
  val m=Regex("(?i)"+key+"[^+\\-0-9]{0,24}([+\\-]?[0-9]+(?:\\.[0-9]+)?)\\s*dB").find(text)
  return m?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(-24f,24f)
 }
 fun r128(key:String):Float?{
  val m=Regex("(?i)"+key+"[^+\\-0-9]{0,16}([+\\-]?[0-9]+)").find(text)
  val v=m?.groupValues?.get(1)?.toFloatOrNull()?:return null
  return (v/256f+5f).coerceIn(-24f,24f)
 }
 val track=db("REPLAYGAIN_TRACK_GAIN")?:r128("R128_TRACK_GAIN")
 val album=db("REPLAYGAIN_ALBUM_GAIN")?:r128("R128_ALBUM_GAIN")
 return if(track==null&&album==null)null else RgTag(track,album)
}
fun readReplayGain(ctx:Context,song:Song):RgTag?{
 ReplayGainState.cached(song.id)?.let{return it}
 if(ReplayGainState.has(song.id))return null
 var tag:RgTag?=null
 try{
  val f=File(song.path)
  if(f.isFile&&f.canRead()){
   val head=4*1024*1024;val tail=1024*1024
   f.inputStream().use{ins->
    val buf=ByteArray(head);var n=0
    while(n<head){val r=ins.read(buf,n,head-n);if(r<0)break;n+=r}
    tag=parseReplayGain(buf.copyOf(n))
    if(tag==null&&f.length()>head+tail){
     java.io.RandomAccessFile(f,"r").use{raf->
      raf.seek(f.length()-tail);val tb=ByteArray(tail);raf.readFully(tb)
      tag=parseReplayGain(tb)
     }
    }
   }
  }
 }catch(e:Exception){}
 if(tag==null){
  // Fallback URI (path tidak terbaca): baca awal stream saja.
  try{ctx.contentResolver.openInputStream(song.uri)?.use{ins->
   val buf=ByteArray(2*1024*1024);var n=0
   while(n<buf.size){val r=ins.read(buf,n,buf.size-n);if(r<0)break;n+=r}
   tag=parseReplayGain(buf.copyOf(n))
  }}catch(e:Exception){}
 }
 ReplayGainState.put(song.id,tag)
 return tag
}
// Tag RG lagu tertentu dibaca SEBELUM Garam open (cache dulu), agar
// volume tidak meloncat di awal lagu karena tag async belum tiba.
fun rgDbForSong(ctx:Context,song:Song,s:Settings):Float?{
 if(!s.replayGain||s.bitPerfect)return null
 val t=readReplayGain(ctx,song)?:return null
 return if(s.rgMode=="album")t.albumDb?:t.trackDb else t.trackDb?:t.albumDb}
// ---------- Jalur Sinyal: data nyata dari player + AudioManager ----------
fun audioFormatOf(player:ExoPlayer):Format?{
 return try{
  player.currentTracks.groups.firstOrNull{it.type==C.TRACK_TYPE_AUDIO&&it.isSelected}
   ?.let{g->(0 until g.length).firstOrNull{g.isTrackSelected(it)}?.let{g.getTrackFormat(it)}}
 }catch(e:Exception){null}
}
fun outputDeviceName(ctx:Context):String{
 return try{
  val am=ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  val dev=am.activePlaybackConfigurations.firstOrNull()?.audioDeviceInfo
   ?:am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    .firstOrNull{it.type==AudioDeviceInfo.TYPE_USB_DEVICE||it.type==AudioDeviceInfo.TYPE_USB_HEADSET}
   ?:am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    .firstOrNull{it.type!=AudioDeviceInfo.TYPE_BUILTIN_SPEAKER}
   ?:am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull()
  if(dev==null)"Tidak terdeteksi" else{
   val kind=when(dev.type){
    AudioDeviceInfo.TYPE_USB_DEVICE,AudioDeviceInfo.TYPE_USB_HEADSET->"USB"
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,AudioDeviceInfo.TYPE_BLE_HEADSET->"Bluetooth"
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,AudioDeviceInfo.TYPE_WIRED_HEADSET->"Kabel"
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER->"Speaker HP"
    else->"Perangkat audio"}
   val name=dev.productName?.toString()?.trim().orEmpty()
   if(name.isBlank()||name.equals(kind,true))kind else "$kind · $name"
  }
 }catch(e:Exception){"Tidak terdeteksi"}
}
fun outputSampleRate(ctx:Context):String{
 return try{
  val am=ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  val v=am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
  if(v==null||v<=0)"tidak dilaporkan Android"
  else "%,d Hz".format(v).replace(',', '.')
 }catch(e:Exception){"tidak dilaporkan Android"}
}
object CoverCache{
 val map=mutableStateMapOf<String,ImageBitmap>()
 val accents=mutableMapOf<String,Color>()
 val missingAt=mutableMapOf<String,Long>()
 val noEmbedded=mutableSetOf<Long>()
 private var bytes=0L
 var version by mutableStateOf(0)
 val gate=kotlinx.coroutines.sync.Semaphore(2)
 val inflight=mutableSetOf<String>()
 fun put(k:String,v:ImageBitmap){
  map.remove(k)?.let{bytes-=it.width.toLong()*it.height*4}
  map[k]=v;bytes+=v.width.toLong()*v.height*4;missingAt.remove(k.substringBeforeLast('-'))
  while((bytes>32L*1024*1024||map.size>320)&&map.size>1){
   val old=map.keys.first();if(old==k)break
   val ov=map.remove(old)?:break;bytes-=ov.width.toLong()*ov.height*4}}
 fun clear(){map.clear();accents.clear();missingAt.clear();noEmbedded.clear();inflight.clear();bytes=0;version++}
 fun retryMissing(){missingAt.clear();noEmbedded.clear();accents.clear();version++}
}
// Satu-satunya ExoPlayer di proses ini. UI dan MediaSessionService WAJIB
// instance yang sama; dua builder terpisah = suara dobel (race startService
// vs setContent di v0.2.5). Automix/crossfade hanya main volume di player ini.
object PlayerHolder{
 @Volatile private var instance:ExoPlayer?=null
 fun get(ctx:Context):ExoPlayer=instance?:synchronized(this){
  instance?:run{
   val appCtx=ctx.applicationContext
   // AudioProcessor Rust disisipkan selalu; ia passthrough total saat
   // toggle OFF/bit-perfect (parameter enabled=false di snapshot Rust).
   val factory=object:androidx.media3.exoplayer.DefaultRenderersFactory(appCtx){
    override fun buildAudioSink(context:Context,enableFloatOutput:Boolean,
     enableAudioTrackPlaybackParams:Boolean):androidx.media3.exoplayer.audio.AudioSink=
     androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
      .setEnableFloatOutput(enableFloatOutput)
      .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
       .build()}
   ExoPlayer.Builder(appCtx,factory).setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true)
    .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build()
  }.also{instance=it}}
}
class PlaybackService:MediaLibraryService(){
 // Tahap 4: MediaLibraryService (turunan MediaSessionService) supaya satu
 // sesi dipakai bersama oleh notifikasi, tombol media, dan Android Auto.
 // Sesi yang sama tetap dibangun di atas PlayerHolder, jadi jalur putar
 // tidak berubah.
 private var session:MediaLibrarySession?=null
 private val handler=android.os.Handler(android.os.Looper.getMainLooper())
 private var lastNotifKey=""
 private var promoted=false
 private var notifCover:android.graphics.Bitmap?=null
 private var notifCoverId=-1L
 private var songsById:Map<Long,Song>?=null
 private var songsLoading=false
 private var lyricDoc:Pair<Long,LyricDoc>?=null
 private var lastLyricLine=""
 private var currentLyricLine=""
 private var lyricNotifOn=false
 private var notifLyricSongId=-1L
 private var desktopView:android.widget.TextView?=null
 private var statusView:android.widget.TextView?=null
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
 private fun ensureChannel(){
  val nm=getSystemService(NotificationManager::class.java)
  nm?.createNotificationChannel(NotificationChannel("pemutaran","Pemutaran",NotificationManager.IMPORTANCE_LOW))
  nm?.cancel(1002);try{nm?.deleteNotificationChannel("lirik_channel")}catch(e:Exception){}}
 private fun songOf(player:ExoPlayer):Song?{
  val id=player.currentMediaItem?.mediaId?.toLongOrNull()?:return null
  if(songsById?.containsKey(id)!=true){
   if(!songsLoading){songsLoading=true
    scope.launch{val loaded=withContext(Dispatchers.IO){loadSongs(this@PlaybackService).associateBy{it.id}}
     songsById=loaded;songsLoading=false;lastNotifKey="";refreshNotification();scheduleLoop();pushWidget()}}
   return null}
  return songsById?.get(id)}
 // Notifikasi UI BAWAAN Media3/Android (DefaultMediaNotificationProvider
 // di onCreate): panel media sistem, sampul, seekbar, kontrol, warna dari
 // sampul. Tidak ada builder custom yang menimpa id 1001 lagi.
 private fun refreshNotification(){ /* provider bawaan sinkron sendiri */ }
 // Widget pemutar: hanya ditulis/digambar ulang saat keadaan berubah.
 // Sampul 256 px dibuat sekali per lagu, jadi widget tidak pernah membuka
 // berkas audio dan tidak ada polling.
 private var widgetKey=""
 private var widgetCoverSong=-1L
 private fun pushWidget(){
  try{
   val player=PlayerHolder.get(this)
   val song=songOf(player)
   val key="${song?.id}|${player.isPlaying}"
   if(key==widgetKey)return
   widgetKey=key
   if(song==null){NowPlayingWidget.clear(this);scope.launch{NowPlayingWidget.refresh(this@PlaybackService)}
    return}
   NowPlayingWidget.write(this,song.title,song.artist,player.isPlaying)
   if(widgetCoverSong!=song.id){
    widgetCoverSong=song.id
    scope.launch{
     val bmp=withContext(Dispatchers.IO){runCatching{Covers.bitmap(this@PlaybackService,song,256)}.getOrNull()}
     if(bmp!=null)withContext(Dispatchers.IO){runCatching{
      java.io.FileOutputStream(java.io.File(cacheDir,NowPlayingWidget.COVER_FILE)).use{bmp.compress(
       android.graphics.Bitmap.CompressFormat.JPEG,85,it)}}}
     NowPlayingWidget.refresh(this@PlaybackService)}}
   else scope.launch{NowPlayingWidget.refresh(this@PlaybackService)}
  }catch(e:Exception){}}
 private val lyricCmd=SessionCommand("com.m.player.LYRICS",Bundle.EMPTY)
 private val closeCmd=SessionCommand("com.m.player.CLOSE",Bundle.EMPTY)
 private var lastBtnKey=""
 private fun mediaButtons():List<CommandButton>{
  val prefs=getSharedPreferences("mplayer",0);val out=mutableListOf<CommandButton>()
  if(prefs.getBoolean("notifLyricBtn",true))out+=CommandButton.Builder(CommandButton.ICON_UNDEFINED)
   .setCustomIconResId(R.drawable.ic_notif_lyrics).setDisplayName("Lirik")
   .setSessionCommand(lyricCmd).setSlots(CommandButton.SLOT_BACK_SECONDARY).build()
  if(prefs.getBoolean("notifCloseBtn",true))out+=CommandButton.Builder(CommandButton.ICON_UNDEFINED)
   .setCustomIconResId(R.drawable.ic_notif_close).setDisplayName("Tutup")
   .setSessionCommand(closeCmd).setSlots(CommandButton.SLOT_FORWARD_SECONDARY).build()
  return out}
 private fun checkNotifButtons(){
  val prefs=getSharedPreferences("mplayer",0)
  val key="${prefs.getBoolean("notifLyricBtn",true)}|${prefs.getBoolean("notifCloseBtn",true)}"
  if(key!=lastBtnKey){lastBtnKey=key;try{session?.setMediaButtonPreferences(mediaButtons())}catch(e:Exception){}}}
 private inner class NotifCallback:MediaLibrarySession.Callback{
  // ---------- Android Auto: browse album/artis/daftar putar dari Room ----------
  override fun onGetLibraryRoot(session:MediaLibrarySession,
   browser:MediaSession.ControllerInfo,params:MediaLibraryService.LibraryParams?)=
   Futures.immediateFuture(LibraryResult.ofItem(AutoLibrary.root(),params))
  override fun onGetItem(session:MediaLibrarySession,
   browser:MediaSession.ControllerInfo,mediaId:String):ListenableFuture<LibraryResult<MediaItem>>{
   val item=AutoLibrary.item(this@PlaybackService,mediaId)
    ?:return Futures.immediateFuture(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
   return Futures.immediateFuture(LibraryResult.ofItem(item,null))}
  override fun onGetChildren(session:MediaLibrarySession,
   browser:MediaSession.ControllerInfo,parentId:String,page:Int,pageSize:Int,
   params:MediaLibraryService.LibraryParams?):
   ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> =
   Futures.immediateFuture(LibraryResult.ofItemList(
    AutoLibrary.children(this@PlaybackService,parentId),params))
  // Auto bisa menekan "putar" pada album/artis/daftar putar: isinya dijabarkan
  // jadi lagu nyata dengan media item yang sama seperti di aplikasi.
  override fun onSetMediaItems(session:MediaSession,controller:MediaSession.ControllerInfo,
   mediaItems:MutableList<MediaItem>,startIndex:Int,startPositionMs:Long):
   ListenableFuture<MediaSession.MediaItemsWithStartPosition>{
   val resolved=AutoLibrary.resolve(this@PlaybackService,mediaItems)
   if(resolved.isEmpty())return Futures.immediateFuture(
    MediaSession.MediaItemsWithStartPosition(mediaItems,startIndex,startPositionMs))
   return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(
    resolved,startIndex.coerceIn(0,resolved.size-1),startPositionMs))}
  override fun onAddMediaItems(session:MediaSession,controller:MediaSession.ControllerInfo,
   mediaItems:MutableList<MediaItem>):ListenableFuture<MutableList<MediaItem>>{
   val resolved=AutoLibrary.resolve(this@PlaybackService,mediaItems)
   return Futures.immediateFuture((if(resolved.isEmpty())mediaItems else resolved).toMutableList())}

  override fun onConnect(session:MediaSession,controller:MediaSession.ControllerInfo)=
   MediaSession.ConnectionResult.AcceptedResultBuilder(session)
    .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
     .buildUpon().add(lyricCmd).add(closeCmd).build()).build()
  override fun onCustomCommand(session:MediaSession,controller:MediaSession.ControllerInfo,
   customCommand:SessionCommand,args:Bundle):ListenableFuture<SessionResult>{
   when(customCommand.customAction){
    "com.m.player.LYRICS"->{
     // Tombol lirik: nyala/matikan lirik mengambang (desktop). Belum ada
     // izin overlay -> buka aplikasi, jangan diam saja.
     val prefs=getSharedPreferences("mplayer",0)
     if(Build.VERSION.SDK_INT>=23&&!android.provider.Settings.canDrawOverlays(this@PlaybackService)){
      try{startActivity(Intent(this@PlaybackService,MainActivity::class.java)
       .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}catch(e:Exception){}}
     else prefs.edit().putBoolean("lyricDesktop",!prefs.getBoolean("lyricDesktop",false)).apply()}
    "com.m.player.CLOSE"->{
     // Tombol X: jeda + panel hilang + service berhenti. Player tidak
     // di-stop supaya antrean/posisi tetap bisa dilanjut dari aplikasi.
     try{PlayerHolder.get(this@PlaybackService).pause()}catch(e:Exception){}
     try{stopForeground(STOP_FOREGROUND_REMOVE)}catch(e:Exception){}
     try{getSystemService(NotificationManager::class.java)?.cancel(1001)}catch(e:Exception){}
     stopSelf()}}
   return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))}}
 private fun overlayView(top:Boolean):android.widget.TextView?{
  if(Build.VERSION.SDK_INT>=23&&!android.provider.Settings.canDrawOverlays(this))return null
  val wm=getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
  val tv=android.widget.TextView(this).apply{
   setTextColor(android.graphics.Color.WHITE);textSize=if(top)13f else 16f
   setPadding(36,18,36,18);gravity=android.view.Gravity.CENTER
   background=android.graphics.drawable.GradientDrawable().apply{
    setColor(0xCC15181F.toInt());cornerRadius=99f}}
  @Suppress("DEPRECATION") val type=if(Build.VERSION.SDK_INT>=26)
   android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
   else android.view.WindowManager.LayoutParams.TYPE_PHONE
  val lp=android.view.WindowManager.LayoutParams(
   android.view.WindowManager.LayoutParams.WRAP_CONTENT,
   android.view.WindowManager.LayoutParams.WRAP_CONTENT,type,
   android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
    android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
   android.graphics.PixelFormat.TRANSLUCENT)
  lp.gravity=if(top)android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
   else android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
  lp.y=if(top)90 else 260
  if(!top){var dx=0f;var dy=0f;var ox=0;var oy=0
   tv.setOnTouchListener{v,e->when(e.action){
    android.view.MotionEvent.ACTION_DOWN->{dx=e.rawX;dy=e.rawY;ox=lp.x;oy=lp.y;true}
    android.view.MotionEvent.ACTION_MOVE->{lp.x=ox+(e.rawX-dx).toInt()
     lp.y=oy-(e.rawY-dy).toInt();try{wm.updateViewLayout(v,lp)}catch(ex:Exception){};true}
    else->true}}}
  try{wm.addView(tv,lp)}catch(e:Exception){return null}
  return tv}
 private fun removeOverlay(top:Boolean){
  val v=if(top)statusView else desktopView;if(v==null)return
  try{(getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).removeView(v)}
  catch(e:Exception){}
  if(top)statusView=null else desktopView=null}
 // Baris lirik aktif jadi judul panel notifikasi, subjudul "Judul - Artis".
 // Metadata item diganti di tempat (uri/id/artwork sama), jalur putar tidak disentuh.
 private fun setNotifMetadata(player:ExoPlayer,title:String,artist:String){
  try{val item=player.currentMediaItem?:return
   if(item.mediaMetadata.title?.toString()==title&&
      item.mediaMetadata.artist?.toString()==artist)return
   val idx=player.currentMediaItemIndex
   val md=item.mediaMetadata.buildUpon().setTitle(title).setArtist(artist).build()
   player.replaceMediaItem(idx,item.buildUpon().setMediaMetadata(md).build())
  }catch(e:Exception){}}
 private fun tickLyrics():Boolean{
  try{
   val prefs=getSharedPreferences("mplayer",0);val player=PlayerHolder.get(this)
   val wantDesktop=prefs.getBoolean("lyricDesktop",false)
   val wantStatus=false
   val wantNotif=prefs.getBoolean("lyricNotif",true)
   if(!wantDesktop)removeOverlay(false);if(!wantStatus)removeOverlay(true)
   if(wantNotif!=lyricNotifOn){lyricNotifOn=wantNotif
    if(!wantNotif){currentLyricLine="";lastLyricLine=""
     songOf(player)?.let{setNotifMetadata(player,it.title,it.artist)}}
    else lastLyricLine=""}
   if(!wantDesktop&&!wantStatus&&!wantNotif)return false
   val song=songOf(player)?:return player.isPlaying
   if(song.id!=notifLyricSongId){notifLyricSongId=song.id;lastLyricLine=""}
   if(lyricDoc?.first!=song.id){lyricDoc=song.id to (LyricCache.get(song.id)?:LyricDoc(emptyList(),""))
    scope.launch{val d=withContext(Dispatchers.IO){loadLyricDocCached(this@PlaybackService,song)}
     if(lyricDoc?.first==song.id)lyricDoc=song.id to d}}
   val pos=player.currentPosition
   val line=cleanLyricText(lyricDoc?.second?.lines?.lastOrNull{it.time in 0..pos}?.text?:"")
   if(line.isBlank()){
    if(wantNotif&&lastLyricLine.isNotBlank()){lastLyricLine="";currentLyricLine=""
     setNotifMetadata(player,song.title,song.artist)}
    return player.isPlaying}
   if(wantDesktop){if(desktopView==null)desktopView=overlayView(false);desktopView?.text=line}
   if(wantStatus){if(statusView==null)statusView=overlayView(true);statusView?.text=line}
   if(wantNotif&&line!=lastLyricLine){lastLyricLine=line;currentLyricLine=line
    setNotifMetadata(player,line,"${song.title} - ${song.artist}")}
   return player.isPlaying
  }catch(e:Exception){return false}}
 // Loop lirik hanya jalan saat memutar dan ada fitur lirik aktif (temuan 4).
 // Jeda/layar mati/fitur mati = loop berhenti; dibangunkan listener player
 // dan perubahan prefs, bukan polling 500ms selamanya.
 private var focusPause=false;private var loopScheduled=false
 private fun scheduleLoop(){
  if(loopScheduled)return;loopScheduled=true;handler.post(loop)}
 private val prefListener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
  if(key=="notifLyricBtn"||key=="notifCloseBtn")checkNotifButtons()
  if(key=="lyricDesktop"||key=="lyricStatus"||key=="lyricNotif")scheduleLoop()}
 private val loop=object:Runnable{override fun run(){
  loopScheduled=false
  if(tickLyrics()){loopScheduled=true;handler.postDelayed(this,500)}}}
 private fun keepForegroundForFocusPause(){try{session?.let{onUpdateNotification(it,true)}}catch(e:Exception){}} override fun onUpdateNotification(session:MediaSession,startInForegroundRequired:Boolean){super.onUpdateNotification(session,startInForegroundRequired||focusPause)} override fun onCreate(){super.onCreate(); AppData.init(this);Covers.init(this);ensureChannel()
  getSharedPreferences("mplayer",0).registerOnSharedPreferenceChangeListener(prefListener)
  setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this)
   .setNotificationId(1001).setChannelId("pemutaran").build())
  if(session==null){val pi=android.app.PendingIntent.getActivity(this,0,
   Intent(this,MainActivity::class.java).putExtra("openPlayer",true)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
   android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
  session=MediaLibrarySession.Builder(this,PlayerHolder.get(this),NotifCallback())
   .setSessionActivity(pi).setMediaButtonPreferences(mediaButtons()).build()
  addSession(session!!)}
  PlayerHolder.get(this).addListener(object:Player.Listener{override fun onPlaybackSuppressionReasonChanged(reason:Int){focusPause=reason==Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS;if(focusPause)keepForegroundForFocusPause()} 
   override fun onIsPlayingChanged(v:Boolean){
    // Ikon play/pause notifikasi wajib ikut berubah saat jeda/putar dari
    // mana pun; dulu hanya promosi saat play sehingga ikon bisa basi.
    lastNotifKey="";refreshNotification();scheduleLoop();pushWidget()}
   override fun onPositionDiscontinuity(oldPosition:Player.PositionInfo,
    newPosition:Player.PositionInfo,reason:Int){scheduleLoop()}
   override fun onMediaItemTransition(item:MediaItem?,reason:Int){
    lastNotifKey="";refreshNotification();scheduleLoop();pushWidget()
    // Cover notif: artworkUri albumart sering kosong/gagal di Android baru,
    // tanam artworkData lagu aktif saja supaya panel media besar ada covernya.
    val player=PlayerHolder.get(this@PlaybackService)
    if(item==null||item.mediaMetadata.artworkData!=null)return
    val idx=player.currentMediaItemIndex;val song=songOf(player)?:return
    scope.launch{val bytes=withContext(Dispatchers.IO){
      val bmp=((if(notifCoverId==song.id)notifCover else null)?:Covers.bitmap(this@PlaybackService,song,384))
       ?:try{android.graphics.BitmapFactory.decodeResource(resources,R.drawable.ic_launcher_image)}catch(e:Exception){null}
      bmp?.let{b0->val b=if(maxOf(b0.width,b0.height)>384){val sc=384f/maxOf(b0.width,b0.height)
        android.graphics.Bitmap.createScaledBitmap(b0,(b0.width*sc).toInt().coerceAtLeast(1),(b0.height*sc).toInt().coerceAtLeast(1),true)}else b0
       val out=java.io.ByteArrayOutputStream();b.compress(android.graphics.Bitmap.CompressFormat.JPEG,80,out);out.toByteArray()}}
     if(bytes!=null&&player.currentMediaItemIndex==idx&&
        player.currentMediaItem?.mediaId==item.mediaId&&
        player.currentMediaItem?.mediaMetadata?.artworkData==null){
      val md=item.mediaMetadata.buildUpon().setArtworkData(bytes,MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()
      try{player.replaceMediaItem(idx,item.buildUpon().setMediaMetadata(md).build())}catch(e:Exception){}}}}
   override fun onPlaybackStateChanged(st:Int){refreshNotification()}})
  checkNotifButtons();scheduleLoop()}
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  val player=PlayerHolder.get(this)
  when(intent?.action){
   "com.m.player.TOGGLE"->if(player.isPlaying)player.pause() else player.play()
   "com.m.player.NEXT"->player.seekToNext()
   "com.m.player.PREV"->player.seekToPrevious()}
  return super.onStartCommand(intent,flags,startId)}
 override fun onGetSession(controllerInfo:MediaSession.ControllerInfo):MediaLibrarySession?=session
 override fun onDestroy(){handler.removeCallbacks(loop);loopScheduled=false
  getSharedPreferences("mplayer",0).unregisterOnSharedPreferenceChangeListener(prefListener)
  removeOverlay(false);removeOverlay(true)
  try{stopForeground(STOP_FOREGROUND_REMOVE)}catch(e:Exception){}
  promoted=false;session?.release();session=null;scope.cancel();super.onDestroy()}
}

object PlayerOpenRequest{var tick by mutableStateOf(0)} object AbBypassUi{var holding by mutableStateOf(false)}
class MainActivity:ComponentActivity(){
 private fun handleOpenPlayer(i:Intent?){
  if(i?.getBooleanExtra("openPlayer",false)==true){PlayerOpenRequest.tick++;i.removeExtra("openPlayer")}}
 override fun onCreate(b:Bundle?){
  super.onCreate(b);enableEdgeToEdge()
  // Fondasi data: Room/DataStore siap sebelum komposisi membaca, data
  // lama dipindahkan sekali di sini, lalu scan berkala dijadwalkan.
  AppData.init(this);Covers.init(this);LibraryStore.migrateIfNeeded(this)
  ScanWorker.schedule(this)
  handleOpenPlayer(intent)
  takeAudioIntent(intent);startService(Intent(this,PlaybackService::class.java));setContent{App()}}
 override fun onNewIntent(i:Intent){super.onNewIntent(i);setIntent(i);handleOpenPlayer(i);takeAudioIntent(i)}
 // File lagu yang dibuka dari luar: ditampung, bukan langsung diputar.
 private fun takeAudioIntent(i:Intent?){
  val uris=audioIntentUris(i)
  if(uris.isNotEmpty())IncomingAudio.pending.addAll(uris)}
}
fun hasPerm(ctx:Context)=ContextCompat.checkSelfPermission(ctx,if(Build.VERSION.SDK_INT>=33)Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED
// Scan MediaStore sekarang lewat cache Room (ScanRepository): yang baru
// atau berubah saja yang ditulis, hasil baca selalu dari Room.
fun loadSongs(ctx:Context):List<Song> = ScanRepository.songs(ctx)
fun loadSongsDirect(ctx:Context):List<Song>{
 val out=mutableListOf<Song>();val uri=MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
 val cols=arrayOf(MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.ALBUM,MediaStore.Audio.Media.DURATION,MediaStore.Audio.Media.DATA,MediaStore.Audio.Media.ALBUM_ID,MediaStore.Audio.Media.YEAR,MediaStore.Audio.Media.SIZE,MediaStore.Audio.Media.DATE_ADDED,MediaStore.Audio.Media.DATE_MODIFIED)
 try{ctx.contentResolver.query(uri,cols,"${MediaStore.Audio.Media.IS_MUSIC}!=0",null,"${MediaStore.Audio.Media.TITLE} ASC")?.use{c->
  while(c.moveToNext()){val id=c.getLong(0);out+=Song(id,c.getString(1)?.ifBlank{null}?:"Tanpa Judul",c.getString(2)?.takeIf{it.isNotBlank()&&it!="<unknown>"}?:"Artis Tidak Diketahui",c.getString(3)?.takeIf{it.isNotBlank()&&it!="<unknown>"}?:"Album Tidak Diketahui",c.getLong(4),ContentUris.withAppendedId(uri,id),c.getString(5)?:"",c.getLong(6),c.getInt(7),c.getLong(8),c.getLong(9),c.getLong(10))}
 }}catch(e:Exception){}
 return out
}
fun applyTagOverrides(p:SharedPreferences,list:List<Song>):List<Song>{
 val obj=try{JSONObject(p.getString("tagOverrides","{}"))}catch(e:Exception){return list}
 return list.map{s->val o=obj.optJSONObject(s.id.toString())
  if(o==null)s else s.copy(title=o.optString("title",s.title),artist=o.optString("artist",s.artist),
   album=o.optString("album",s.album),year=o.optString("year").toIntOrNull()?:s.year)}}
// File lagu dari file manager atau hasil unduhan (ACTION_VIEW /
// ACTION_SEND): URI ditampung dulu, diproses Compose saat siap, lalu
// masuk antrean tanpa mengganggu lagu yang sedang jalan.
object IncomingAudio{val pending=androidx.compose.runtime.mutableStateListOf<Uri>()}
fun audioIntentUris(i:Intent?):List<Uri>{
 if(i==null)return emptyList()
 @Suppress("DEPRECATION")
 val one=(i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
 @Suppress("DEPRECATION")
 val many=i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: emptyList()
 return when(i.action){
  Intent.ACTION_VIEW->listOfNotNull(i.data)
  Intent.ACTION_SEND->listOfNotNull(one)
  Intent.ACTION_SEND_MULTIPLE->many
  else->emptyList()}}
fun songFromUri(ctx:Context,uri:Uri):Song?{
 return try{
  val mmr=android.media.MediaMetadataRetriever()
  mmr.setDataSource(ctx,uri)
  fun meta(k:Int)=mmr.extractMetadata(k)?.takeIf{it.isNotBlank()}
  val t=meta(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
  val ar=meta(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
  val al=meta(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)
  val dur=meta(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L
  val yr=meta(android.media.MediaMetadataRetriever.METADATA_KEY_YEAR)?.take(4)?.toIntOrNull()?:0
  mmr.release()
  var name:String?=null
  try{ctx.contentResolver.query(uri,
   arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use{c->
   if(c.moveToFirst()){val ix=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
    if(ix>=0)name=c.getString(ix)}}}catch(e:Exception){}
  val fallback=((name?:uri.lastPathSegment?:uri.toString()).substringAfterLast('/'))
   .substringBeforeLast('.')
  Song(id=-kotlin.math.abs(uri.toString().hashCode()).toLong()-1L,
   title=t?:fallback,artist=ar?:"Artis Tidak Diketahui",
   album=al?:"Album Tidak Diketahui",duration=dur,uri=uri,path=uri.toString(),
   albumId=-1L,year=yr,size=0L,dateAdded=System.currentTimeMillis())
 }catch(e:Exception){null}}
fun mediaItem(s:Song):MediaItem{
 return MediaItem.Builder().setUri(s.uri).setMediaId(s.id.toString())
  .setMediaMetadata(MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist)
   .setAlbumTitle(s.album).apply{
    albumArtUri(s)?.let{setArtworkUri(it)}}.build()).build()}
data class LyricWord(val time:Long,val text:String,val spaceAfter:Boolean=false)
fun joinLyricWords(words:List<LyricWord>):String=buildString{
 words.forEachIndexed{i,w->append(w.text);if(w.spaceAfter&&i<words.size-1)append(" ")}}
data class LyricLine(val time:Long,val text:String,val words:List<LyricWord> = emptyList())
data class LyricDoc(val lines:List<LyricLine>,val source:String)
// Regex dikompilasi sekali, bukan tiap tick loop lirik service (temuan 4).
private val lyricRegexBrace=Regex("""\{\\[^}]*\}""")
private val lyricRegexBr=Regex("""<br\s*/?>""",RegexOption.IGNORE_CASE)
private val lyricRegexTag=Regex("""<[^>]+>""")
private val lyricRegexVoice1=Regex("""^\s*(?:v\s*:\s*[12]|v[12])\s*[:.\-]?\s*""",RegexOption.IGNORE_CASE)
private val lyricRegexVoice2=Regex("""\b(?:v\s*:\s*[12]|v[12])\s*[:.\-]\s*""",RegexOption.IGNORE_CASE)
private val lyricRegexSpace=Regex("""\s+""")
fun cleanLyricText(raw:String):String=raw
 .replace(lyricRegexBrace,"")
 .replace(lyricRegexBr," ")
 .replace(lyricRegexTag,"")
 .replace("&amp;","&").replace("&lt;","<").replace("&gt;",">")
 .replace("&quot;","\"").replace("&#39;","'").replace("&apos;","'")
 .replace("\\N"," ").replace("\\n"," ").replace("\\h"," ")
 .replace(lyricRegexVoice1,"")
 .replace(lyricRegexVoice2,"")
 .replace(lyricRegexSpace," ").trim()
fun lyricClock(raw:String):Long{
 val t=raw.trim().removeSuffix("s").replace(",",".")
 if(t.isEmpty())return -1
 if(!t.contains(":"))return ((t.toDoubleOrNull()?:return -1)*1000).toLong()
 val parts=t.split(":");var sec=0.0
 for(part in parts){sec=sec*60+(part.toDoubleOrNull()?:return -1)}
 return (sec*1000).toLong()}
fun parseCueLyrics(text:String):List<LyricLine>{
 val out=mutableListOf<LyricLine>()
 text.replace("\r\n","\n").split(Regex("\n\\s*\n")).forEach{block->
  val lines=block.lines().map{it.trim()}.filter{it.isNotBlank()}
  val ti=lines.indexOfFirst{it.contains("-->")};if(ti<0)return@forEach
  val start=lyricClock(lines[ti].substringBefore("-->"))
  val body=cleanLyricText(lines.drop(ti+1).joinToString(" "))
  if(start>=0&&body.isNotBlank())out+=LyricLine(start,body)}
 return out.sortedBy{it.time}}
fun parseAssLyrics(text:String):List<LyricLine>{
 val out=mutableListOf<LyricLine>()
 text.lineSequence().forEach{raw->
  if(!raw.startsWith("Dialogue:",true))return@forEach
  val f=raw.substringAfter(":").split(",",limit=10);if(f.size<10)return@forEach
  val start=lyricClock(f[1]);var body=f[9]
  val words=mutableListOf<LyricWord>();var at=start
  Regex("""\{\\[kK](\d+)\}([^{]*)""").findAll(body).forEach{m->
   val seg=m.groupValues[2];val w=cleanLyricText(seg)
   if(seg.firstOrNull()?.isWhitespace()==true&&words.isNotEmpty())
    words[words.size-1]=words.last().copy(spaceAfter=true)
   if(w.isNotBlank())words+=LyricWord(at,w,seg.lastOrNull()?.isWhitespace()==true)
   else if(seg.any{it.isWhitespace()}&&words.isNotEmpty())
    words[words.size-1]=words.last().copy(spaceAfter=true)
   at+=(m.groupValues[1].toLongOrNull()?:0)*10}
  body=cleanLyricText(body)
  if(start>=0&&body.isNotBlank())out+=LyricLine(start,body,words)}
 return out.sortedBy{it.time}}
fun parseTtmlLyrics(text:String):List<LyricLine>{
 val out=mutableListOf<LyricLine>()
 Regex("""<p\b([^>]*)>(.*?)</p>""",setOf(RegexOption.DOT_MATCHES_ALL,RegexOption.IGNORE_CASE))
  .findAll(text).forEach{m->
   val begin=Regex("""begin="([^"]+)"""").find(m.groupValues[1])?.groupValues?.get(1)?:""
   val start=lyricClock(begin);val inner=m.groupValues[2]
   val spans=Regex("""<span\b([^>]*)>(.*?)</span>""",
    setOf(RegexOption.DOT_MATCHES_ALL,RegexOption.IGNORE_CASE)).findAll(inner).toList()
   val words=spans.mapIndexedNotNull{idx,sp->
     val b=Regex("""begin="([^"]+)"""").find(sp.groupValues[1])?.groupValues?.get(1)?:""
     val seg=sp.groupValues[2];val txt=cleanLyricText(seg)
     val between=spans.getOrNull(idx+1)?.let{inner.substring(sp.range.last+1,it.range.first)}?:""
     val space=seg.lastOrNull()?.isWhitespace()==true||
      between.replace(lyricRegexTag,"").any{it.isWhitespace()}||
      Regex("""<br\s*/?>""",RegexOption.IGNORE_CASE).containsMatchIn(between)
     if(lyricClock(b)>=0&&txt.isNotBlank())LyricWord(lyricClock(b),txt,space) else null}
   val body=cleanLyricText(inner)
   if(body.isNotBlank())out+=LyricLine(start,body,words)}
 return out.sortedBy{it.time}}
fun normalizeEditedLyrics(text:String):String=text.lineSequence().joinToString("\n"){raw->
 val line=raw.trimStart()
 when{
  Regex("""^(\d{1,2})\.(\d{2,3})\]""").containsMatchIn(line)->
   line.replaceFirst(Regex("""^(\d{1,2})\.(\d{2,3})\]"""),"[00:$1.$2]")
  Regex("""^\d+:\d+(?:[.:]\d+)?\]""").containsMatchIn(line)->"[$line"
  else->raw}}
fun parseLyrics(text0:String):List<LyricLine>{
 val text=normalizeEditedLyrics(text0)
 val trimmed=text.trimStart('\uFEFF',' ','\n','\r','\t')
 if(trimmed.startsWith("<?xml",true)||trimmed.contains("<tt",true)||
  trimmed.contains("<p ",true))parseTtmlLyrics(text).let{if(it.isNotEmpty())return it}
 if(trimmed.startsWith("WEBVTT",true)||text.contains("-->"))
  parseCueLyrics(text).let{if(it.isNotEmpty())return it}
 if(text.contains("Dialogue:",true)||text.contains("[Events]",true))
  parseAssLyrics(text).let{if(it.isNotEmpty())return it}
 val lineRe=Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")
 val wordRe=Regex("""<(\d+):(\d+)(?:[.:](\d+))?>([^<]*)""")
 fun ms(m:MatchResult):Long{val min=m.groupValues[1].toLongOrNull()?:0
  val sec=m.groupValues[2].toLongOrNull()?:0
  val frac=(m.groupValues[3]+"00").take(3).toLongOrNull()?:0
  return min*60_000+sec*1000+frac}
 val out=mutableListOf<LyricLine>()
 text.lineSequence().forEach{raw->
  val line=raw.trim()
  if(line.isBlank())return@forEach
  if(Regex("""^\[(ti|ar|al|by|offset|re|ve|length|au|id):""",RegexOption.IGNORE_CASE)
   .containsMatchIn(line))return@forEach
  val stamps=lineRe.findAll(line).toList()
  val words=mutableListOf<LyricWord>()
  wordRe.findAll(line).forEach{m->
   val seg=m.groupValues[4];val w=cleanLyricText(seg)
   if(seg.firstOrNull()?.isWhitespace()==true&&words.isNotEmpty())
    words[words.size-1]=words.last().copy(spaceAfter=true)
   if(w.isNotBlank())words+=LyricWord(ms(m),w,seg.lastOrNull()?.isWhitespace()==true)
   else if(seg.any{it.isWhitespace()}&&words.isNotEmpty())
    words[words.size-1]=words.last().copy(spaceAfter=true)}
  val content=cleanLyricText(line.replace(lineRe,""))
  if(content.isBlank()&&words.isEmpty())return@forEach
  val shown=content.ifBlank{joinLyricWords(words)}
  if(stamps.isEmpty())out+=LyricLine(-1,shown,words)
  else stamps.forEach{m->out+=LyricLine(ms(m),shown,words)}
 }
 val firstTimed=out.indexOfFirst{it.time>=0}
 val cleaned=if(firstTimed>0)out.filterIndexed{i,line->i>=firstTimed||line.time>=0} else out
 return cleaned.sortedBy{it.time}
}
fun parseLrc(text:String):List<Pair<Long,String>> =parseLyrics(text).map{it.time to it.text}

// Kunci baris antrean harus stabil saat digeser, tapi antrean boleh berisi
// lagu yang sama dua kali (id sama). Kuncinya jadi id + urutan kemunculan.
fun queueKey(list:List<Song>,i:Int):String{
 if(i !in list.indices)return "?"
 val id=list[i].id
 var n=0
 for(k in 0 until i)if(list[k].id==id)n++
 return "$id#$n"}
fun queueIndexOfKey(list:List<Song>,key:Any?):Int{
 val raw=key?.toString()?:return -1
 val id=raw.substringBefore('#').toLongOrNull()?:return -1
 val want=raw.substringAfter('#',"0").toIntOrNull()?:0
 var seen=0
 for(i in list.indices)if(list[i].id==id){if(seen==want)return i;seen++}
 return -1}
// Sel pegangan geser: satu-satunya titik awal drag supaya long-press menu
// dan scroll tetap seperti sebelumnya.
@Composable fun DragHandleCell(modifier:Modifier){
 val haptics=LocalYumaHaptics.current
 Box(modifier.size(30.dp),contentAlignment=Alignment.Center){
  Icon(Icons.Outlined.DragHandle,null,
   tint=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.45f),modifier=Modifier.size(18.dp))}}
data class Actions(
 val play:(List<Song>,Int)->Unit,val toggle:()->Unit,val next:()->Unit,val prev:()->Unit,
 val seek:(Long)->Unit,val playNext:(Song)->Unit,val queuePlay:(Int)->Unit,
 val queueRemove:(Int)->Unit,val queueMove:(Int,Int)->Unit,val queueClear:()->Unit,
 val removeSongFromQueue:(Long)->Unit,
 val rescan:()->Unit,val setSleep:(Int)->Unit)
data class SongActions(
 val playNext:(Song)->Unit,val addPlaylist:(Song)->Unit,val info:(Song)->Unit,
 val hide:(Song)->Unit,val delete:(Song)->Unit,val goAlbum:(Song)->Unit,val goArtist:(Song)->Unit,
 val removeFromPlaylist:((Song)->Unit)?=null,val bulkDelete:(List<Song>)->Unit={})

val JakartaFamily=FontFamily(
 Font(R.font.plus_jakarta_regular,FontWeight.Normal),
 Font(R.font.plus_jakarta_medium,FontWeight.Medium),
 Font(R.font.plus_jakarta_semibold,FontWeight.SemiBold),
 Font(R.font.plus_jakarta_bold,FontWeight.Bold),
 Font(R.font.plus_jakarta_extrabold,FontWeight.ExtraBold))
// Skala tipografi 11.19: token Material3, ukuran = ukuran dominan lama (visual nyaris sama).
fun jakartaTypography():Typography{val d=Typography()
 // Token Type Yuma (letterSpacing) di atas Plus Jakarta yang sudah ada;
 // Mplayer tidak punya pilihan font, jadi font Yuma tidak ditambah.
 fun st(t:androidx.compose.ui.text.TextStyle,size:Float,lh:Float,ls:Float=0f)=
 t.copy(fontFamily=JakartaFamily,fontSize=size.sp,lineHeight=lh.sp,letterSpacing=ls.sp)
 return Typography(
 displayLarge=st(d.displayLarge,23f,28f),displayMedium=st(d.displayMedium,22f,27f),
 displaySmall=st(d.displaySmall,20f,25f),headlineLarge=st(d.headlineLarge,20f,25f),
 headlineMedium=st(d.headlineMedium,19f,24f),headlineSmall=st(d.headlineSmall,17.5f,22f),
 titleLarge=st(d.titleLarge,17.5f,22f),titleMedium=st(d.titleMedium,15.5f,20f,0.15f),
 titleSmall=st(d.titleSmall,14.5f,19f,0.1f),bodyLarge=st(d.bodyLarge,15f,21f,0.5f),
 bodyMedium=st(d.bodyMedium,13.5f,19f,0.25f),bodySmall=st(d.bodySmall,12.5f,17.5f,0.4f),
 labelLarge=st(d.labelLarge,14f,18f,0.1f),labelMedium=st(d.labelMedium,12f,16f,0.5f),
 labelSmall=st(d.labelSmall,11f,15f,0.5f))}
// Token bentuk YumaDesignShapes/Tokens + SettingsDimensions: pil penuh,
 // sheet 28, kartu 18-24, kontrol 14, thumbnail 12, border alpha .22.
val ShapePill=RoundedCornerShape(99.dp)
val ShapeSheet=RoundedCornerShape(28.dp)
val ShapePlayer=RoundedCornerShape(32.dp)
val ShapeLarge=RoundedCornerShape(24.dp)
val ShapeCard=RoundedCornerShape(18.dp)
val ShapeControl=RoundedCornerShape(14.dp)
val ShapeSmall=RoundedCornerShape(10.dp)
val ShapeTiny=RoundedCornerShape(6.dp)
// Token ukuran: satu angka buat tepi konten, tombol bar atas, dan panel,
// supaya semua layar duduk di garis yang sama.
val Edge=12.dp              // tepi kiri/kanan konten: bar atas, daftar, mini player
val TopBtn=48.dp            // pil tombol bar atas (visual = area sentuh)
val ShapePanel=RoundedCornerShape(36.dp) // panel bawah: radius 36 seperti miniplayer
val TopIcon=22.dp           // ikon di dalam pil
val PanelMargin=12.dp       // jarak panel dari tepi layar
val PanelMaxW=520.dp        // lebar maks panel
val PanelPad=12.dp          // padding isi panel (merata 12)
val PanelPadCompact=12.dp   // padding isi panel ringkas
val PanelHandleW=40.dp
val PanelHandleH=4.dp
const val PanelMaxH=640     // tinggi maks panel (dp)
// ---------- App root: player, crossfade nyata, sleep, gapless ----------
@Composable fun App(){
 val ctx=LocalContext.current
 val prefs=remember{ctx.getSharedPreferences("mplayer",0)}
 var settings by remember{mutableStateOf(loadSettings(prefs))}
 fun updateSettings(sIn:Settings){
  var s=sIn;val old=settings
  // Otomatis eksklusif: yang baru dinyalakan mematikan lawannya.
  if(s.eqOn&&s.engineTone&&!s.experimental)s=if(!old.eqOn&&s.eqOn)s.copy(engineTone=false) else s.copy(eqOn=false);if(s.eqOn&&s.autoEqOn)s=if(!old.eqOn&&s.eqOn)s.copy(autoEqOn=false) else s.copy(eqOn=false)
   
  settings=s;saveSettings(prefs,s)}
 var songs by remember{mutableStateOf<List<Song>>(emptyList())}
 var granted by remember{mutableStateOf(hasPerm(ctx))}
 val scope=rememberCoroutineScope()
 fun rescan(){
  try{MediaScannerConnection.scanFile(ctx,arrayOf(Environment.getExternalStorageDirectory().absolutePath),null,null)}catch(e:Exception){}
  scope.launch{val list=withContext(Dispatchers.IO){loadSongs(ctx)}
   val playCounts=LibraryStore.playCounts()
   songs=applyTagOverrides(prefs,list).map{it.copy(plays=playCounts[it.id]?:0)}
   prefs.edit().putLong("lastScan",System.currentTimeMillis()).apply();CoverCache.retryMissing()}
 }
 val notifLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
 // Izin media diminta saat fitur dipakai (tombol di layar daftar lagu),
 // bukan otomatis saat app dibuka. Izin notifikasi menyusul saat
 // pemutaran pertama, bukan saat install.
 val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted=it;if(it)rescan()}
 LaunchedEffect(Unit){if(granted)rescan()}
 val player=remember{PlayerHolder.get(ctx)}
 var queue by remember{mutableStateOf<List<Song>>(emptyList())}
 var index by remember{mutableIntStateOf(-1)}
 var playing by remember{mutableStateOf(false)}
 // Izin notifikasi diminta sekali, saat pemutaran pertama.
 LaunchedEffect(playing){
  if(playing&&Build.VERSION.SDK_INT>=33&&
   ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=
    android.content.pm.PackageManager.PERMISSION_GRANTED&&
   !prefs.getBoolean("askedNotif",false)){
   prefs.edit().putBoolean("askedNotif",true).apply()
   notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)}}
 val posState=remember{mutableLongStateOf(0L)};var pos by posState
 val durState=remember{mutableLongStateOf(0L)};var dur by durState
 var sleepEnd by remember{mutableLongStateOf(0L)} // epoch ms, 0=mati
 var sleepEndOfTrack by remember{mutableStateOf(false)}
 var fadeInStart by remember{mutableLongStateOf(0L)}
 val settingsRef=rememberUpdatedState(settings)
 val queueRef=rememberUpdatedState(queue)
 val indexRef=rememberUpdatedState(index)
 val sleepEotRef=rememberUpdatedState(sleepEndOfTrack)

 fun persistQueue(list:List<Song>,idx:Int,posMs:Long,playingNow:Boolean){
  if(list.isEmpty())return
  LibraryStore.saveQueue(list,idx,posMs,playingNow)}
 // Engine Garam: transport asli di Rust/AAudio, ExoPlayer jadi cermin
 // bisu (volume 0, repeat-one) buat MediaSession/notifikasi/lirik.
 // Gagal open = failover ExoPlayer normal, pola Garam Player asli.
 // Tahap 4: fallback Garam tidak lagi memberi notifikasi/toast. Pindah ke
 // jalur ExoPlayer cukup dicatat di log; status di layar Engine tetap ada.
 fun playList(list:List<Song>,i:Int){
  if(list.isEmpty())return
  fadeInStart=0
  queue=list;index=i.coerceIn(0,list.size-1)
  player.setMediaItems(list.map{mediaItem(it)},index,0)
  val s=settingsRef.value;val song=list[index]
  val garamOk=s.garamEngine&&Garam.openAndPlay(ctx,song,s,rgDbForSong(ctx,song,s))
  if(garamOk){
   player.repeatMode=Player.REPEAT_MODE_ONE;player.shuffleModeEnabled=false
   try{player.volume=0f}catch(e:Exception){}
   playing=true
  }else{
   // Codec/format yang tidak didukung engine: langsung jalur biasa, tanpa
   // toast atau notifikasi apa pun.
   if(s.garamEngine)Log.w("MplayerGaram","failover ExoPlayer: ${Garam.lastError}")
   Garam.stop()
   player.repeatMode=s.repeat;player.shuffleModeEnabled=s.shuffle
   try{player.volume=1f}catch(e:Exception){}
  }
  player.prepare();player.play()
  try{val svc=Intent(ctx,PlaybackService::class.java).setAction("com.m.player.PLAY")
   if(Build.VERSION.SDK_INT>=26)ctx.startForegroundService(svc)
   else ctx.startService(svc)}catch(e:Exception){}
  prefs.edit().putLong("lastSongId",list[index].id).apply()
  persistQueue(list,index,0L,true)
 }
 // File dari luar: masuk antrean. Kalau antrean kosong, file itu yang
 // mulai diputar; kalau ada lagu jalan, cuma ditambah di belakang.
 LaunchedEffect(IncomingAudio.pending.size){
  if(IncomingAudio.pending.isEmpty())return@LaunchedEffect
  val uris=IncomingAudio.pending.toList()
  IncomingAudio.pending.clear()
  val added=withContext(Dispatchers.IO){uris.mapNotNull{songFromUri(ctx,it)}}
  if(added.isEmpty())return@LaunchedEffect
  if(queue.isEmpty()){
   val base=songs.filter{o->added.none{it.id==o.id}}+added
   val at=base.indexOfFirst{it.id==added.first().id}.coerceAtLeast(0)
   playList(base,at)
  }else{
   val fresh=added.filter{a->queue.none{it.id==a.id}}
   if(fresh.isNotEmpty()){
    queue=queue+fresh
    fresh.forEach{player.addMediaItem(mediaItem(it))}}}
 }
 // autoplay sekali setelah lagu termuat
 var autoplayDone by remember{mutableStateOf(false)}
 LaunchedEffect(songs){
  if(!autoplayDone&&songs.isNotEmpty()){
   autoplayDone=true
   // activity dibuat ulang saat service masih putar: pulihkan antrean dari
   // player yang sama, jangan mulai jalur kedua
   if(queue.isEmpty()&&player.mediaItemCount>0){
    val restored=(0 until player.mediaItemCount).map{i->
     val item=player.getMediaItemAt(i)
     songs.firstOrNull{it.id.toString()==item.mediaId}?:Song(
      item.mediaId.toLongOrNull()?:-1L,item.mediaMetadata.title?.toString()?:"Tanpa Judul",
      item.mediaMetadata.artist?.toString()?:"Artis Tidak Diketahui",
      item.mediaMetadata.albumTitle?.toString()?:"Album Tidak Diketahui",0,
      item.localConfiguration?.uri?:Uri.EMPTY,"",0,0,0,0)}
    if(restored.isNotEmpty()){queue=restored;index=player.currentMediaItemIndex.coerceIn(0,restored.size-1)
     playing=player.isPlaying}}
   else if(queue.isEmpty()&&player.mediaItemCount==0&&
    LibraryStore.queueSnapshot()!=null){
    val snap=LibraryStore.queueSnapshot()!!
    val byId=songs.associateBy{it.id}
    val restored=snap.ids.mapNotNull{byId[it]}
    if(restored.isNotEmpty()){
     val idx=snap.index.coerceIn(0,restored.size-1)
     var savedPos=snap.positionMs.coerceAtLeast(0)
     val d=restored[idx].duration
     if(d>0&&savedPos>=d-2000)savedPos=0L
     queue=restored;index=idx;pos=savedPos
     player.setMediaItems(restored.map{mediaItem(it)},idx,savedPos)
     player.repeatMode=settings.repeat;player.shuffleModeEnabled=settings.shuffle
     player.prepare()
     player.playWhenReady=settings.autoplay&&snap.playing
     playing=player.playWhenReady
    }else if(settings.autoplay){
     val lastId=prefs.getLong("lastSongId",-1)
     val sorted=sortedSongs(songs,settings.sort)
     val i=sorted.indexOfFirst{it.id==lastId}.coerceAtLeast(0)
     if(sorted.isNotEmpty())playList(sorted,i)}
   }
   else if(settings.autoplay&&queue.isEmpty()){
    val lastId=prefs.getLong("lastSongId",-1)
    val hid=prefs.getStringSet("hidden",emptySet())!!.toSet()
    val blk=prefs.getStringSet("blockedFolders",emptySet())!!.toSet()
    val cst=prefs.getStringSet("customFolders",emptySet())!!.toSet()
    val visible=songs.filter{it.id.toString() !in hid&&it.duration>=settings.minDurSec*1000L&&
     (File(it.path).parentFile?.name?:"") !in blk&&
     (settings.scanMedia||cst.any{cf->it.path.startsWith(cf)})}
    val sorted=sortedSongs(visible,settings.sort)
    val i=sorted.indexOfFirst{it.id==lastId}.coerceAtLeast(0)
    if(sorted.isNotEmpty())playList(sorted,i)
   }
  }
 }
 DisposableEffect(player){
  val l=object:Player.Listener{
   override fun onPlayWhenReadyChanged(v:Boolean,reason:Int){
if(Garam.active){
// Pause/play dari notifikasi/headset masuk lewat ExoPlayer cermin.
if(!v&&Garam.playing)Garam.pause() else if(v&&!Garam.playing)Garam.play()
playing=Garam.playing}}
override fun onIsPlayingChanged(v:Boolean){
    if(Garam.active){
     // Pause/play dari notifikasi/headset masuk lewat ExoPlayer cermin.
     // Buffering cermin Mplay (FLAC) bukan niat pause: sinkron Garam dari playWhenReady, bukan isPlaying.
     playing=Garam.playing
    }else playing=v
    Log.w("MplayerDsp","isPlaying=$v pos=${player.currentPosition} state=${player.playbackState} vol=${player.volume}")}
   override fun onMediaItemTransition(item:MediaItem?,reason:Int){
    if(Garam.active&&reason==Player.MEDIA_ITEM_TRANSITION_REASON_SEEK&&
     item?.mediaId?.toLongOrNull()!=Garam.songId){
     // Next/prev dari notifikasi: cermin pindah, Garam ikut pindah.
     val ni=player.currentMediaItemIndex
     if(ni in queueRef.value.indices){playList(queueRef.value,ni);return}}
    if(Garam.active&&reason==Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)return
    index=player.currentMediaItemIndex
    queueRef.value.getOrNull(index)?.let{song->
     prefs.edit().putLong("lastSongId",song.id).apply()
     persistQueue(queueRef.value,index,0L,player.playWhenReady)
     if(reason==Player.MEDIA_ITEM_TRANSITION_REASON_AUTO||reason==Player.MEDIA_ITEM_TRANSITION_REASON_SEEK){
      LibraryStore.bumpPlay(song.id)}}
    val s=settingsRef.value
    if(reason==Player.MEDIA_ITEM_TRANSITION_REASON_AUTO){
     if(sleepEotRef.value){sleepEndOfTrack=false;player.pause();return}
     if((s.automix||s.fade)&&!s.bitPerfect)fadeInStart=System.currentTimeMillis()
     if(!s.gapless&&!s.automix&&!s.fade){
      // gapless mati = jeda nyata antarlagu
      player.pause();scope.launch{delay(800);if(!sleepEotRef.value&&player.playWhenReady)player.play()}
     }
    }
   }
   override fun onPositionDiscontinuity(oldPosition:Player.PositionInfo,
    newPosition:Player.PositionInfo,reason:Int){
    if(Garam.active&&!Garam.syncing&&reason==Player.DISCONTINUITY_REASON_SEEK&&
     kotlin.math.abs(newPosition.positionMs-oldPosition.positionMs)>1500){
     Log.w("MplayerGaram","seek notifikasi -> ${newPosition.positionMs}")
     Garam.seekTo(newPosition.positionMs)}}
   override fun onPlaybackStateChanged(st:Int){if(!Garam.active)dur=player.duration.coerceAtLeast(0);Log.w("MplayerDsp","state=$st pos=${player.currentPosition} dur=$dur")}
   override fun onPlayerError(error:PlaybackException){
    Log.w("MplayerDsp","playerError code=${error.errorCode} msg=${error.message}",error)
    if(Garam.active){/* cermin error, Garam tetap jalan */}
    else if(player.hasNextMediaItem()){player.seekToNext();player.prepare();player.play()} else player.pause()}
  }
  player.addListener(l);onDispose{player.removeListener(l)}
 }
 // Selesai lagu / error Engine Garam: maju antrean atau failover Exo.
 DisposableEffect(Unit){
  Garam.onCompletion={
   val q=queueRef.value;val i=indexRef.value;val s=settingsRef.value
   when{
    q.isEmpty()||i !in q.indices->{Garam.stop();playing=false}
    sleepEotRef.value->{sleepEndOfTrack=false;Garam.stop();player.pause();playing=false}
    s.repeat==Player.REPEAT_MODE_ONE->playList(q,i)
    s.shuffle&&q.size>1->{var n=i;while(n==i)n=q.indices.random();playList(q,n)}
    i<q.size-1->playList(q,i+1)
    s.repeat==Player.REPEAT_MODE_ALL->playList(q,0)
    else->{Garam.stop();player.pause();playing=false;pos=0}}}
  Garam.onError={msg->
   if(Garam.active){
    val p=Garam.positionMs();val was=Garam.playing
    Log.w("MplayerGaram","error tengah lagu, failover ExoPlayer di $p: $msg")
    Garam.stop()
    player.repeatMode=settingsRef.value.repeat
    player.shuffleModeEnabled=settingsRef.value.shuffle
    try{player.volume=1f}catch(e:Exception){}
    Garam.syncing=true;player.seekTo(indexRef.value,p);Garam.syncing=false
    if(was)player.play();playing=was}}
  onDispose{Garam.onCompletion=null;Garam.onError=null}}
 // Toggle Engine Garam di tengah lagu: pindah jalur di posisi sama.
 LaunchedEffect(settings.garamEngine){
  val song=queueRef.value.getOrNull(indexRef.value)
  if(settings.garamEngine&&song!=null&&!Garam.active&&(playing||player.isPlaying)){
   val p=player.currentPosition
   if(Garam.openAndPlay(ctx,song,settingsRef.value,
     rgDbForSong(ctx,song,settingsRef.value),p)){
    player.repeatMode=Player.REPEAT_MODE_ONE;player.shuffleModeEnabled=false
    try{player.volume=0f}catch(e:Exception){};playing=true
   }else Log.w("MplayerGaram","toggle Garam gagal, tetap di ExoPlayer: ${Garam.lastError}")}
  else if(!settings.garamEngine&&Garam.active){
   val p=Garam.positionMs();val was=Garam.playing;Garam.stop()
   player.repeatMode=settingsRef.value.repeat
   player.shuffleModeEnabled=settingsRef.value.shuffle
   try{player.volume=1f}catch(e:Exception){}
   Garam.syncing=true;player.seekTo(indexRef.value,p);Garam.syncing=false
   if(was)player.play() else player.pause();playing=was}}
 // Kurva EQ/preset/ReplayGain berubah -> teruskan ke DSP Garam.
 LaunchedEffect(settings,ReplayGainState.tag){SystemWide.apply(ctx,settings)
  if(Garam.active&&ReplayGainState.songId==Garam.songId)
   Garam.applySettings(ctx,settings,ReplayGainState.chosenDb(settings.rgMode))}
 // sleep timer
 LaunchedEffect(sleepEnd){
  if(sleepEnd>0){val wait=sleepEnd-System.currentTimeMillis();if(wait>0)delay(wait);Garam.pause();player.pause();sleepEnd=0}
 }
 // terapkan DSP setiap setting/sesi berubah (efek persisten di AudioFx)
 LaunchedEffect(settings,player.audioSessionId,playing,Garam.active){AudioFx.apply(player,settings,ctx,Garam.active)}
 LaunchedEffect(settings.repeat,settings.shuffle){
  if(Garam.active){player.repeatMode=Player.REPEAT_MODE_ONE;player.shuffleModeEnabled=false}
  else{player.repeatMode=settings.repeat;player.shuffleModeEnabled=settings.shuffle}}
 LaunchedEffect(settings.dspSpeed,settings.bitPerfect){try{player.setPlaybackSpeed(if(settings.bitPerfect)1f else settings.dspSpeed)}catch(e:Exception){}}
 // polling posisi + crossfade volume nyata
 LaunchedEffect(player){
  var lastPersist=0L
  while(true){
   if(Garam.active){pos=Garam.positionMs();dur=Garam.durationMs
    if(playing!=Garam.playing)playing=Garam.playing}
   else{pos=player.currentPosition.coerceAtLeast(0);dur=player.duration.coerceAtLeast(0)}
   val nowMs=System.currentTimeMillis()
   if(nowMs-lastPersist>2000&&queueRef.value.isNotEmpty()){
    lastPersist=nowMs
    persistQueue(queueRef.value,if(Garam.active)indexRef.value else player.currentMediaItemIndex,pos,if(Garam.active)Garam.playing else player.isPlaying)}
   val pi=player.currentMediaItemIndex
   if(!Garam.active&&pi in queueRef.value.indices&&indexRef.value!=pi&&queueRef.value[pi].id.toString()==player.currentMediaItem?.mediaId)index=pi
   val s=settingsRef.value
   try{
    val cap=(if(s.limiter&&!s.bitPerfect)0.95f else 1f)*
     ReplayGainState.factor(s.replayGain,s.bitPerfect,s.rgMode)
    val cfMs=(s.crossfadeSec*1000).toLong().coerceAtLeast(500)
    val hasNext=indexRef.value>=0&&(indexRef.value<queueRef.value.size-1||s.repeat==Player.REPEAT_MODE_ALL)
    var vol=cap
    if((s.automix||s.fade)&&!s.bitPerfect&&player.isPlaying){
     val remain=dur-pos
     when{
      dur>0&&remain in 1..cfMs&&hasNext->vol=(cap*remain.toFloat()/cfMs).coerceIn(0.03f,cap)
      fadeInStart>0->{
       val el=System.currentTimeMillis()-fadeInStart
       if(el<cfMs)vol=(cap*el.toFloat()/cfMs).coerceIn(0.03f,cap) else fadeInStart=0
      }
     }
    }else if(fadeInStart>0&&!(s.automix||s.fade))fadeInStart=0
    if(Garam.active){if(player.volume!=0f)player.volume=0f}
    else if(abs(player.volume-vol)>0.01f)player.volume=vol
   }catch(e:Exception){}
   if(sleepEotRef.value&&(player.isPlaying||Garam.playing)&&dur>0&&dur-pos<350){sleepEndOfTrack=false;Garam.pause();player.pause()}
   delay(if(player.isPlaying||Garam.playing)200 else 600)
  }
 }
 val current=queue.getOrNull(index)
 LaunchedEffect(current?.id){
  val song=current
  ReplayGainState.songId=song?.id?:-1L
  ReplayGainState.tag=null
  if(song!=null){
   val t=withContext(Dispatchers.IO){readReplayGain(ctx,song)}
   if(ReplayGainState.songId==song.id)ReplayGainState.tag=t
  }
 }
 val dark=when(settings.themeMode){"light"->false;"system"->isSystemInDarkTheme();else->true}
 // Sumber aksen: cover=ekstrak sampul lagu aktif, system=Material You HP, manual=titik warna.
 var coverAccent by remember{mutableStateOf<Color?>(null)}
 LaunchedEffect(current?.id,current?.albumId,settings.accentSource,CoverCache.version){
  val song=current
  if(settings.accentSource!="cover"||song==null){coverAccent=null;return@LaunchedEffect}
  val cached=CoverCache.accents["acc-${song.id}"]
  if(cached!=null){coverAccent=cached;return@LaunchedEffect}
  val extracted=withContext(Dispatchers.IO){extractCoverAccent(ctx,song)}
  coverAccent=extracted?:accentFor(song);CoverCache.accents["acc-${song.id}"]=coverAccent!!
 }
 // Sistem: primary Material You dari wallpaper HP (Android 12+), di bawah itu oranye.
 val systemAccent=if(Build.VERSION.SDK_INT>=31)
  (if(dark)dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)).primary
  else Color(0xFFE08A5A)
 // Manual: skema Material You (HCT) dihasilkan MaterialKolor dari seed pilihan.
 val manualScheme=rememberDynamicColorScheme(seedColor=Color(settings.accentSeed),isDark=dark)
 val accentTarget=when(settings.accentSource){
  "manual"->Color(settings.accentSeed)
  "system"->systemAccent
  else->coverAccent?:Color(0xFFE08A5A)
 }
 val accent by animateColorAsState(accentTarget,tween(1200,easing=androidx.compose.animation.core.CubicBezierEasing(0.42f,0f,0.58f,1f)),label="dynamicAccent")//v33:aksen/ambient pindah halus
 val onAccent=if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White
 val actions=remember{Actions(
  play={list,i->playList(list,i)},
  toggle={
   if(Garam.active){
    if(Garam.playing){Garam.pause();player.pause()}
    else{Garam.play();player.play()};playing=Garam.playing}
   else if(settingsRef.value.garamEngine&&queueRef.value.isNotEmpty()&&
    indexRef.value in queueRef.value.indices)playList(queueRef.value,indexRef.value)
   else if(player.isPlaying)player.pause() else{
   if(player.mediaItemCount==0&&songs.isNotEmpty())playList(sortedSongs(songs,settings.sort),0)
   else{fadeInStart=0;try{player.volume=1f}catch(e:Exception){};player.play()}}},
  next={
   if(Garam.active){val q=queueRef.value;val i=indexRef.value;val st=settingsRef.value
    when{st.shuffle&&q.size>1->{var n=i;while(n==i)n=q.indices.random();playList(q,n)}
     i<q.size-1->playList(q,i+1)
     st.repeat==Player.REPEAT_MODE_ALL&&q.isNotEmpty()->playList(q,0)}}
   else{fadeInStart=0;try{player.volume=1f}catch(e:Exception){};player.seekToNext()}},
  prev={
   if(Garam.active){val q=queueRef.value;val i=indexRef.value
    if(Garam.positionMs()>3000){Garam.seekTo(0);Garam.syncing=true;player.seekTo(0);Garam.syncing=false}
    else if(i>0)playList(q,i-1)
    else if(settingsRef.value.repeat==Player.REPEAT_MODE_ALL&&q.isNotEmpty())playList(q,q.size-1)}
   else{fadeInStart=0;try{player.volume=1f}catch(e:Exception){};player.seekToPrevious()}},
  seek={
   if(Garam.active){Garam.seekTo(it);Garam.syncing=true;player.seekTo(it);Garam.syncing=false}
   else{fadeInStart=0;try{player.volume=1f}catch(e:Exception){};player.seekTo(it)}},
  playNext={song->
   if(queue.isEmpty()||index<0)playList(listOf(song),0)
   else{val at=index+1;queue=queue.toMutableList().also{it.add(at,song)};player.addMediaItem(at,mediaItem(song))}
  },
  queuePlay={i->if(i in queue.indices){
   if(Garam.active||settingsRef.value.garamEngine)playList(queue,i)
   else{index=i;fadeInStart=0;try{player.volume=1f}catch(e:Exception){};player.seekTo(i,0);player.play()}}},
  queueRemove={i->
   if(i in queue.indices){
    queue=queue.toMutableList().also{it.removeAt(i)};player.removeMediaItem(i)
    if(i<index)index--;index=index.coerceAtMost(queue.lastIndex)
   }
  },
  queueMove={from,to->
   if(from in queue.indices&&to in queue.indices&&from!=to){
    val list=queue.toMutableList()
    val item=list.removeAt(from);list.add(to,item)
    // Indeks lagu yang sedang diputar mengikuti perpindahannya.
    val cur=index
    index=when{
     cur==from->to
     from<cur&&to>=cur->cur-1
     from>cur&&to<=cur->cur+1
     else->cur}
    queue=list
    try{player.moveMediaItem(from,to)}catch(e:Exception){}
    persistQueue(queue,index.coerceAtLeast(0),pos,playing)
   }
  },
  queueClear={
   val cur=queue.getOrNull(index);if(cur!=null){queue=listOf(cur);index=0
    // buang semua kecuali yang sedang diputar dari player
    for(i in player.mediaItemCount-1 downTo 0)if(i!=player.currentMediaItemIndex)player.removeMediaItem(i)
   }
  },
  removeSongFromQueue={id->
   var i=queue.indexOfFirst{it.id==id}
   while(i>=0){queue=queue.toMutableList().also{it.removeAt(i)};player.removeMediaItem(i);if(i<index)index--;i=queue.indexOfFirst{it.id==id}}
   if(queue.isEmpty())index=-1
  },
  rescan={rescan()},
  setSleep={mins->
   when{mins==0->{sleepEnd=0;sleepEndOfTrack=false}
    mins==-1->{sleepEnd=0;sleepEndOfTrack=true}
    else->{sleepEndOfTrack=false;sleepEnd=System.currentTimeMillis()+mins*60_000L}}
  })}
 val thSpec=tween<Color>(380)
 // Semua bg/panel/sheet dynamic sampul: permukaan dasar dicampur aksen,
 // bukan hitam polos. Aksen sudah beranimasi, permukaan ikut bergeser halus.
 val cBg by animateColorAsState(lerp(if(dark)Color(0xFF0F1115) else Color(0xFFF3F4F7),accent,if(dark)0.17f else 0.10f),thSpec,label="cBg")
 val cOnBg by animateColorAsState(if(dark)Color(0xFFF2F3F5) else Color(0xFF191C22),thSpec,label="cOnBg")
 val cSurf by animateColorAsState(lerp(if(dark)Color(0xFF171A21) else Color(0xFFFFFFFF),accent,if(dark)0.24f else 0.13f),thSpec,label="cSurf")
 val cSurfVar by animateColorAsState(lerp(if(dark)Color(0xFF1E222C) else Color(0xFFE9EBF0),accent,if(dark)0.28f else 0.16f),thSpec,label="cSurfVar")
 val cOnSurfVar by animateColorAsState(if(dark)Color(0xFF9AA1AD) else Color(0xFF596170),thSpec,label="cOnSurfVar")
 val cSurfCont by animateColorAsState(lerp(if(dark)Color(0xFF262B37) else Color(0xFFDDE1E9),accent,if(dark)0.32f else 0.20f),thSpec,label="cSurfCont")
 val cOutline by animateColorAsState(if(dark)Color(0x14FFFFFF) else Color(0x17000000),thSpec,label="cOutline")
 val customScheme=remember(dark,accent,onAccent,cBg,cOnBg,cSurf,cOnBg,cSurfVar,cOnSurfVar,cSurfCont,cOutline){(if(dark)darkColorScheme() else lightColorScheme()).copy(primary=accent,onPrimary=onAccent,secondary=accent,tertiary=accent,primaryContainer=accent.copy(alpha=.22f),onPrimaryContainer=accent,background=cBg,onBackground=cOnBg,surface=cSurf,onSurface=cOnBg,surfaceVariant=cSurfVar,onSurfaceVariant=cOnSurfVar,surfaceContainer=cSurfCont,surfaceContainerHigh=cSurfCont,surfaceContainerHighest=cSurfCont,surfaceContainerLow=cSurf,surfaceContainerLowest=cBg,outline=cOutline,inverseSurface=cSurfCont,inverseOnSurface=cOnBg)}
 // Manual: skema Material You dari seed dipertahankan utuh, tidak
 // ditimpa campuran cBg/cSurf. Glass-nya Haze di atas skema ini.
 fun dimAccent(c:Color):Color{val hsv=FloatArray(3);android.graphics.Color.colorToHSV(c.toArgb(),hsv);hsv[2]=if(dark)(hsv[2]*.55f).coerceAtLeast(.18f) else (hsv[2]*.8f).coerceAtLeast(.25f);return Color(android.graphics.Color.HSVToColor(hsv))}
val scheme=if(settings.accentSource=="manual")manualScheme.copy(primary=Color(settings.accentSeed),onPrimary=onAccent,primaryContainer=dimAccent(Color(settings.accentSeed)),onPrimaryContainer=Color(settings.accentSeed),secondary=dimAccent(Color(settings.accentSeed)),onSecondary=onAccent,tertiary=dimAccent(Color(settings.accentSeed)),onTertiary=onAccent) else customScheme
 MaterialTheme(typography=remember{jakartaTypography()},colorScheme=scheme,
  shapes=remember{Shapes(extraSmall=ShapeSmall,small=ShapeControl,medium=ShapeCard,large=ShapeLarge,extraLarge=ShapeSheet)}){
  val density=androidx.compose.ui.platform.LocalDensity.current
  val hapticsView=androidx.compose.ui.platform.LocalView.current
  val yumaHaptics=remember(hapticsView){YumaHapticsImpl(hapticsView)}
  SideEffect{yumaHaptics.enabled=settings.haptics}
  CompositionLocalProvider(LocalMaterialBlur provides settings.materialBlur,
   LocalYumaHaptics provides yumaHaptics,androidx.compose.ui.platform.LocalDensity provides
   androidx.compose.ui.unit.Density(density.density,density.fontScale*settings.fontScale)){
  Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
   MainScreen(ctx,prefs,songs,granted,
    onRequestPerm={launcher.launch(if(Build.VERSION.SDK_INT>=33)Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)},
    current,queue,index,playing,posState,durState,accent,settings,::updateSettings,actions,
    sleepEnd,sleepEndOfTrack,player)
  }
  }
 }
}

// ---------- Komponen persis simulasi ----------
// Token/pola visual di bawah diadaptasi dari YumaPlayer oleh MuwMix
// (https://github.com/MuwMx/YumaPlayer, GPL-3.0), hanya untuk komponen
// yang padanannya sudah ada di Mplayer; bukan salinan modul Yuma.
@Composable fun Modifier.panelBg(shape:RoundedCornerShape):Modifier=
 // Panel pakai token glass yang sama, cuma tingkat pekatnya.
 glassBg(shape,useHaze=false,solid=true)
@Composable fun Modifier.topBtnBg(bg:Color=MaterialTheme.colorScheme.surfaceContainer):Modifier=
 // Tombol ikon: lingkaran glass presisi seukuran tombol, pakai token
 // glass yang sama (level subtle) jadi highlight tepi atas dan rim
 // hairline-nya identik dengan kartu dan panel.
 glassBg(CircleShape,useHaze=false,subtle=true)
@Composable fun CircleBtn(icon:androidx.compose.ui.graphics.vector.ImageVector?=null,tint:Color=MaterialTheme.colorScheme.onSurface,bg:Color=MaterialTheme.colorScheme.surfaceContainer,size:Dp=TopBtn,label:String?=null,res:Int=0,onClick:()->Unit){
 // Pil tombol Yuma: satu ukuran (44) dan satu ikon (22) buat semua
 // tombol bar atas, jadi menu/A/cari/kembali rata sempurna.
 Box(Modifier.size(size).clip(ShapePill).topBtnBg(bg)
  .noRippleClick(label=label){onClick()},contentAlignment=Alignment.Center){
  if(res!=0)YumaIcon(res,tint,TopIcon)
  else if(icon!=null)Icon(icon,null,tint=tint,modifier=Modifier.size(TopIcon))}}
@Composable fun YumaIcon(res:Int,tint:Color=MaterialTheme.colorScheme.onSurface,
 size:Dp=22.dp,modifier:Modifier=Modifier){
 // Drawable ikon YumaPlayer/MuwMix GPL-3.0 yang padanannya ada di Mplayer.
 Icon(painterResource(res),null,tint=tint,
  modifier=if(size>0.dp)modifier.size(size) else modifier)}
@Composable fun PillIconBtn(res:Int,tint:Color=MaterialTheme.colorScheme.onSurfaceVariant,
 bg:Color=MaterialTheme.colorScheme.surfaceContainer,label:String?=null,onClick:()->Unit){
 Box(Modifier.size(44.dp).clip(CircleShape)
  .glassBg(CircleShape,useHaze=false,subtle=true)
  .noRippleClick(label=label){onClick()},contentAlignment=Alignment.Center){
  YumaIcon(res,tint,22.dp)}}
// Tombol ikon lingkaran: latar glass tepat seukuran tombol, rim hairline
// terang + highlight tepi atas, ikon persis di tengah. accent != null
// dipakai tombol play (satu-satunya tombol yang boleh beraksen).
@Composable fun GlassIconBtn(size:Dp=48.dp,tint:Color=MaterialTheme.colorScheme.onSurface,
 icon:androidx.compose.ui.graphics.vector.ImageVector?=null,res:Int=0,iconSize:Dp=22.dp,
 accent:Color?=null,label:String?=null,onClick:()->Unit){
 Box(Modifier.size(size).clip(CircleShape)
  .then(if(accent!=null)Modifier.background(accent,CircleShape)
    .border(0.8.dp,Brush.verticalGradient(listOf(
      Color.White.copy(alpha=.45f),Color.White.copy(alpha=.10f))),CircleShape)
   else Modifier.glassBg(CircleShape,useHaze=false,subtle=true))
  .noRippleClick(label=label){onClick()},contentAlignment=Alignment.Center){
  if(res!=0)YumaIcon(res,tint,iconSize)
  else if(icon!=null)Icon(icon,null,tint=tint,modifier=Modifier.size(iconSize))}}
@Composable fun DotBtn(tint:Color=MaterialTheme.colorScheme.onSurfaceVariant,
 label:String?="Opsi lagu",onClick:()->Unit){
 // Titik tiga di baris: tanpa background, cuma ikon, area sentuh tetap 48.
 Box(Modifier.size(48.dp).noRippleClick(label=label){onClick()},contentAlignment=Alignment.Center){
  YumaIcon(R.drawable.yuma_more_horiz,tint,22.dp)}}
@Composable fun PrefIconBox(icon:androidx.compose.ui.graphics.vector.ImageVector){
 // Ikon baris netral: aksen hanya untuk yang aktif (lagu aktif, drawer
 // aktif, switch nyala, segmented, chip sort, tombol play).
 Box(Modifier.size(40.dp).clip(CircleShape)
  .glassBg(CircleShape,useHaze=false,subtle=true),
  contentAlignment=Alignment.Center){
  Icon(icon,null,tint=MaterialTheme.colorScheme.onSurfaceVariant,
   modifier=Modifier.size(20.dp))}}
fun prefIcon(label:String):androidx.compose.ui.graphics.vector.ImageVector{
 val l=label.lowercase()
 return when{
  // Spesifik dulu supaya tiap baris Engine/Tampilan dapat ikon beda.
  "autoeq" in l->Icons.Outlined.AutoFixHigh
  "equalizer" in l||"eq manual" in l->Icons.Outlined.Equalizer
  "dsp" in l||"rust" in l||"garam" in l->Icons.Outlined.Memory
  "background" in l||"latar" in l->Icons.Outlined.Wallpaper
  "layar tetap" in l||"tetap aktif" in l->Icons.Outlined.Visibility
  "imersi" in l->Icons.Outlined.Fullscreen
  "geser samping" in l->Icons.Outlined.Swipe
  "bass" in l->Icons.Outlined.Waves
  "virtualizer" in l||"lebar stereo" in l->Icons.Outlined.SurroundSound
  "keras suara" in l||"loudness" in l->Icons.Outlined.VolumeUp
  "kecepatan" in l->Icons.Outlined.Speed
  "limiter" in l||"pembatas" in l||"kompresor" in l->Icons.Outlined.Compress
  "reverb" in l||"ruang" in l->Icons.Outlined.BlurCircular
  "konvolusi" in l||"preset ruang" in l->Icons.Outlined.GraphicEq
  "automix" in l||"crossfade" in l||"transisi" in l->Icons.Outlined.SwapHoriz
  "replaygain" in l||"gain" in l->Icons.Outlined.BarChart
  "ukuran tampilan" in l||"ukuran teks" in l->Icons.Outlined.FormatSize
  "lirik" in l||"karaoke" in l->Icons.Outlined.Lyrics
  "tema" in l||"warna" in l||"aksen" in l->Icons.Outlined.Palette
  "gelap" in l||"hitam" in l->Icons.Outlined.DarkMode
  "blur" in l||"pemburaman" in l||"kabur" in l->Icons.Outlined.BlurOn
  "wallpaper" in l||"sampul" in l||"cover" in l->Icons.Outlined.Image
  "font" in l||"ketebalan" in l||"ukuran teks" in l->Icons.Outlined.TextFields
  "rata" in l||"perataan" in l->Icons.Outlined.FormatAlignCenter
  "timer" in l||"tidur" in l->Icons.Outlined.Timer
  "gestur" in l||"sensitivitas" in l->Icons.Outlined.TouchApp
  "sinkron" in l->Icons.Outlined.Sync
  "cahaya" in l||"glow" in l->Icons.Outlined.AutoAwesome
  "mini" in l||"pemutar" in l||"gaya" in l->Icons.Outlined.PlayCircle
  "tengah" in l->Icons.Outlined.VerticalAlignCenter
  "folder" in l->Icons.Outlined.Folder
  "suara" in l||"audio" in l||"eq" in l->Icons.Outlined.GraphicEq
  else->Icons.Outlined.Tune}}
@Composable fun SimChip(selected:Boolean,onClick:()->Unit,label:@Composable ()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,leadingIcon:(@Composable ()->Unit)?=null){
 // Chip/filter pil Yuma: radius pil penuh, glass, border tipis, padding 14.
 val accent=MaterialTheme.colorScheme.primary
 val shape=ShapePill
 Row(modifier.height(36.dp).graphicsLayer{alpha=if(enabled)1f else .38f}.clip(shape)
  .then(if(selected)Modifier.background(accent) else Modifier.glassBg(shape,useHaze=false,subtle=true))
  .border(0.5.dp,if(selected)accent.copy(alpha=.5f) else Color.Transparent,shape)
  .noRippleClick(enabled=enabled,haptic=YumaHaptic.Segment){onClick()}.padding(horizontal=14.dp),
  verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
  if(leadingIcon!=null){leadingIcon();Spacer(Modifier.width(6.dp))}
  CompositionLocalProvider(LocalContentColor provides if(selected)Color(0xFF171310) else MaterialTheme.colorScheme.onSurface.copy(alpha=.92f)){label()}}}
// Baris chip dalam wadah pil besar gelap glass, popup menu glass
// melayang, navigasi pil melayang, kartu sampul radius besar +
// tombol play lingkaran aksen + indikator titik pil aktif:
// gaya screenshot YumaPlayer oleh MuwMix
// (https://github.com/MuwMx/YumaPlayer, GPL-3.0), diterapkan hanya
// ke padanan yang sudah ada di Mplayer, tanpa fitur baru.
@Composable fun YumaChipBar(modifier:Modifier=Modifier,content:@Composable RowScope.()->Unit){
 Row(modifier.clip(ShapePill).glassBg(ShapePill,useHaze=false,subtle=true)
  .padding(6.dp),verticalAlignment=Alignment.CenterVertically,
  horizontalArrangement=Arrangement.spacedBy(8.dp),content=content)}
@Composable fun YumaDotIndicator(total:Int,active:Int,accent:Color){
 if(total>1)Row(horizontalArrangement=Arrangement.spacedBy(6.dp),
  verticalAlignment=Alignment.CenterVertically){
  repeat(total.coerceAtMost(12)){i->
   Box(Modifier.width(if(i==active)18.dp else 6.dp).height(6.dp)
    .clip(ShapePill).background(
     if(i==active)accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.35f)))}}}
@Composable fun SimSwitch(value:Boolean,onChange:(Boolean)->Unit,enabled:Boolean=true){
 // YumaGooSwitch: 50x28, inset thumb 4, track tembus, titik LED 5,
 // disabled alpha .38. Perilaku klik tetap sama.
 val accent=MaterialTheme.colorScheme.primary
 val thumbX by animateDpAsState(if(value)24.dp else 0.dp,
  spring(dampingRatio=0.52f,stiffness=220f),label="yumaSwitchThumb")
 Box(Modifier.width(54.dp).height(30.dp).graphicsLayer{alpha=if(enabled)1f else .38f}
  .clip(ShapePill)
  .background(if(value)accent.copy(alpha=.35f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha=.72f))
  .border(0.5.dp,if(value)accent.copy(alpha=.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha=.35f),ShapePill)
  .noRippleClick(enabled=enabled,
   haptic=if(value)YumaHaptic.ToggleOff else YumaHaptic.ToggleOn){onChange(!value)}.padding(4.dp),
  contentAlignment=Alignment.CenterStart){
  Box(Modifier.offset(x=thumbX).size(22.dp).shadow(2.dp,CircleShape).clip(CircleShape)
   .background(if(value)accent else Color.White.copy(alpha=.6f)),
   contentAlignment=Alignment.Center){
   Box(Modifier.size(5.dp).clip(CircleShape)
    .background(if(value)Color.White.copy(alpha=.9f) else MaterialTheme.colorScheme.onSurface.copy(alpha=.38f)))}}}
// Pemilih aksen Manual: 12 swatch preset bulat sebaris di popup tengah kecil tanpa label/X; panel utama bersih, swatch terpilih
// bering aksen. Popup ringkas tanpa scrim (belakang transparan): preset, Acak, slider RGB, hex + Simpan.
// Tanpa riwayat warna.
@Composable fun MaterialYouPicker(seed:Int,onSeed:(Int)->Unit){
 val presets=listOf(0xFFE5534B,0xFFE08A5A,0xFFE8B13C,0xFF3ECF6E,0xFF14B8A6,0xFF3D9BE9,
  0xFF6366F1,0xFF7E6FC0,0xFFEC4899,0xFF8D6E63,0xFF7A7A85,0xFFEDEDEA)
  var showPicker by remember{mutableStateOf(false)}
  var draft by remember{mutableStateOf(seed)}
  var draftHex by remember{mutableStateOf("")}
  fun setDraft(c:Int){draft=c;draftHex="%06X".format(c and 0xFFFFFF)}
 Column(Modifier.padding(vertical=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Row(Modifier.fillMaxWidth().noRippleClick(label="Pilih warna"){setDraft(seed);showPicker=true},
    verticalAlignment=Alignment.CenterVertically){
    Box(Modifier.size(32.dp).clip(CircleShape).background(Color(seed))
      .border(1.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=.55f),CircleShape))
    Spacer(Modifier.width(10.dp))
    Text("Pilih warna",Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Bold)
    Text("›",style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)}
  if(showPicker)FloatSheet("",{showPicker=false},compact=true,showClose=false,center=true,shape=ShapeLarge,solid=true){
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
      verticalArrangement=Arrangement.spacedBy(8.dp)){
      presets.chunked(12).forEach{row->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
          row.forEach{c->
            val sel=(c.toInt() and 0xFFFFFF)==(draft and 0xFFFFFF)
            Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(Color(c))
              .then(if(sel)Modifier.border(2.dp,MaterialTheme.colorScheme.primary,CircleShape) else Modifier)
              .noRippleClick(label="Warna preset"){setDraft(c.toInt())})}}}
      Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(draft))
          .border(1.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=.55f),CircleShape))
        Spacer(Modifier.width(10.dp))
        Text("Acak",Modifier.weight(1f).noRippleClick(label="Warna acak"){
          setDraft(android.graphics.Color.HSVToColor(floatArrayOf(
            kotlin.random.Random.Default.nextFloat()*360f,0.65f,0.95f)))},
          style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Bold)}
      listOf("R" to 16,"G" to 8,"B" to 0).forEach{(label,shift)->
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
          Text(label,Modifier.width(16.dp),fontWeight=FontWeight.Bold)
          ThinSlider(((draft shr shift) and 0xFF).toFloat(),{v->setDraft((draft and (0xFF shl shift).inv()) or (v.toInt() shl shift))},Color(draft),Modifier.weight(1f),min=0f,max=255f)}}
      Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Text("#",fontWeight=FontWeight.Bold)
        SimTextField(draftHex,{v->val clean=v.filter{it.isLetterOrDigit()}.uppercase().take(6)
          draftHex=clean
          if(clean.length==6)clean.toLongOrNull(16)?.let{draft=(0xFF000000L or it).toInt()}},
          Modifier.width(120.dp).height(56.dp),singleLine=true,center=true)
        Spacer(Modifier.weight(1f));Button(onClick={onSeed(draft);showPicker=false},modifier=Modifier.height(56.dp),shape=ShapePill){Text("Simpan",fontWeight=FontWeight.Bold)}}}}
  }}
val LocalMaterialBlur=androidx.compose.runtime.compositionLocalOf{true}
val LocalHazeState=androidx.compose.runtime.compositionLocalOf<HazeState?>{null}
@Composable fun GroupCard(padV:Dp=8.dp,content:@Composable ColumnScope.()->Unit){
 // Kartu grup preference: token glass yang sama (subtle), tanpa border
 // dobel, padding dalam 12. padV bawaan 8 supaya layar Lirik tidak berubah.
 Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
  .glassBg(RoundedCornerShape(24.dp),useHaze=false,subtle=true)
  .padding(horizontal=12.dp,vertical=padV),content=content)}

@Composable fun SetSection(t:String,top:Dp=16.dp){
 // Label seksi netral: aksen cuma buat yang aktif.
 Text(t.uppercase(),Modifier.padding(start=6.dp,top=top,bottom=8.dp),
  style=MaterialTheme.typography.labelLarge.copy(letterSpacing=1.2.sp),
  fontWeight=FontWeight.ExtraBold,color=MaterialTheme.colorScheme.onSurfaceVariant)}

// Panel tanpa scrim: matikan dim dan blur bawaan window dialog supaya
// konten di belakang tetap terang; yang gelap cuma panelnya sendiri.
@Composable fun rememberNoDimWindow(){
 val view=androidx.compose.ui.platform.LocalView.current
 SideEffect{
  val window=(view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
  if(window!=null){
   window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND or
    android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
   val lp=window.attributes
   if(lp.dimAmount!=0f){lp.dimAmount=0f;window.attributes=lp}}}}

// Satu token glass untuk semua permukaan Mplayer: tint netral seragam
// (tanpa gradien warna per komponen), highlight putih tipis di tepi atas,
// rim hairline. Tingkat pekat: subtle (baris/kartu/tombol), pekat
// (drawer/miniplayer), solid (panel/sheet). Tidak ada warna aksen di sini;
// aksen cuma dipakai item yang aktif.
@Composable fun Modifier.glassBg(shape:RoundedCornerShape,useHaze:Boolean=true,subtle:Boolean=false,solid:Boolean=false):Modifier{
 // Satu sumber glass untuk semua permukaan: baris, kartu, panel, drawer,
 // miniplayer, tombol, popup, lirik, antrean. Keputusan blur cuma dari
 // satu tempat, LocalMaterialBlur (toggle Material Pemburaman).
 // subtle = baris/kartu, pekat = drawer/miniplayer, solid = panel/sheet.
 //
 // Dua hal yang bikin kaca sebelumnya terasa mati dan diperbaiki di sini:
 // 1. Tint ditumpuk dua kali (tint Haze + background alpha yang sama), jadi
 //    alpha efektifnya 1-(1-a)^2: .32 jadi .54 dan .95 jadi .998 alias opaque.
 //    Sekarang tint cuma sekali, yaitu di Haze saat blur nyala.
 // 2. Isi kaca rata satu warna. Sekarang selalu Brush.verticalGradient
 //    (atas lebih terang) supaya ada kesan cahaya dari atas seperti Yuma.
 val dark=MaterialTheme.colorScheme.background.luminance()<.5f
 val scheme=MaterialTheme.colorScheme
 val surface=scheme.surfaceContainerLow
 val fillA=when{solid->1f;subtle->.50f;else->.68f}//v33:panel/drawer background full
 val hazeState=LocalHazeState.current
 val blurOn=useHaze&&LocalMaterialBlur.current&&hazeState!=null
 // Blur nyala: alpha isi diturunkan karena Haze sudah memberi tint sendiri.
 val eff=if(solid)1f else if(blurOn)fillA*.55f else fillA//v33:solid tidak diturunkan blur
 val fill=Brush.verticalGradient(listOf(
  surface.copy(alpha=(eff*1.28f).coerceAtMost(1f)),
  surface.copy(alpha=if(solid)1f else eff*.82f)))
 // Rim hairline: putih terang di tepi atas turun ke samar di bawah.
 // Tema terang tidak bisa pakai putih (putih di atas putih hilang), jadi
 // di sana rim pakai outlineVariant yang lebih gelap dari isinya.
 val rim=if(dark)Brush.verticalGradient(listOf(
   Color.White.copy(alpha=.16f),Color.White.copy(alpha=.045f)))
  else Brush.verticalGradient(listOf(
   scheme.outlineVariant.copy(alpha=.55f),scheme.outlineVariant.copy(alpha=.18f)))
 val rimW=if(subtle).6.dp else .8.dp
 var m:Modifier=this
 if(blurOn)m=m.hazeChild(hazeState!!,shape,HazeStyle(
   backgroundColor=scheme.background,
   tints=listOf(HazeTint(surface.copy(alpha=eff))),
   blurRadius=20.dp,noiseFactor=.02f,
   fallbackTint=HazeTint(surface.copy(alpha=eff))))
 return m.background(fill,shape).border(rimW,rim,shape)}

// Sisa token/pola di bawah diadaptasi dari YumaPlayer oleh MuwMix
// (https://github.com/MuwMx/YumaPlayer, GPL-3.0): BaseLayoutItems,
// LibraryFilterChipBar, FloatingNavigationToolbar/NavigationTabItem,
// NavigationTitle, ToolbarOverflowMenu, DraggableScrollBarOverlay,
// FadingEdge, RevealOnAppear, YumaTextField, PreferenceSelectionSheet,
// YumaSelectionIndicators, SineWaveLine, YumaAmbientCanvas,
// YumaRollingText, GlassScaffold, LyricsGlassStyle/LyricsTextWrapping,
// shimmer, BottomSheetMenu/NewMenuComponents. Hanya padanan yang sudah
// ada di Mplayer; bukan salinan modul Yuma dan tanpa fitur baru.
private object YumaRevealSeen{val keys=mutableSetOf<String>()}
@Composable fun Modifier.yumaReveal(key:String):Modifier{
 // RevealOnAppear Yuma: 520ms, naik 20dp, sekali per item.
 val should=remember(key){key !in YumaRevealSeen.keys}
 if(!should)return this
 val progress=remember(key){Animatable(0f)}
 LaunchedEffect(key){YumaRevealSeen.keys.add(key)
  progress.animateTo(1f,tween(520,easing=CubicBezierEasing(0.2f,0f,0f,1f)))}
 return graphicsLayer{alpha=progress.value
  translationY=(1f-progress.value)*20.dp.toPx()}}
fun Modifier.yumaFadingEdge(bottom:Dp=12.dp,scrolled:Boolean=true):Modifier=
 // Fading edge atas dibuang total: baris yang scroll ke atas hilang tegas
 // di batas bar atas (clipToBounds di konten), tanpa pita blur. Fade
 // bawah tetap tipis 12dp.
 graphicsLayer{compositingStrategy=CompositingStrategy.Offscreen}
 .drawWithContent{drawContent()
  if(bottom>0.dp)drawRect(Brush.verticalGradient(
   0f to Color.Black.copy(alpha=.92f),0.45f to Color.Black.copy(alpha=.30f),
   1f to Color.Transparent,
   startY=size.height-bottom.toPx(),endY=size.height),
   blendMode=BlendMode.DstIn)}
// Fading edge atas cuma nyala kalau daftar sudah discroll turun, jadi
// baris/card/label pertama tidak kepotong blur di posisi paling atas.
@Composable fun rememberListScrolled(state:LazyListState):Boolean{
 val v by remember(state){derivedStateOf{state.firstVisibleItemIndex>0||state.firstVisibleItemScrollOffset>0}}
 return v}
@Composable fun rememberGridScrolled(state:LazyGridState):Boolean{
 val v by remember(state){derivedStateOf{state.firstVisibleItemIndex>0||state.firstVisibleItemScrollOffset>0}}
 return v}
@Composable fun rememberScrollScrolled(state:ScrollState):Boolean{
 val v by remember(state){derivedStateOf{state.value>0}}
 return v}
@Composable fun Modifier.yumaScrollCurve():Modifier{
 // ScrollCurve Yuma: tepi 13% viewport, rotasi maks 18, skala min .94,
 // alpha min .80, cameraDistance 12. Hanya item daftar yang sudah ada.
 var progress by remember{mutableFloatStateOf(0f)}
 return onGloballyPositioned{coords->
  val rootH=coords.findRootCoordinates().size.height.toFloat()
  if(rootH>0f){
   val center=coords.positionInWindow().y+coords.size.height/2f
   val edge=rootH*0.13f
   progress=when{
    center<edge->-((edge-center)/edge).coerceIn(0f,1f)
    center>rootH-edge->((center-(rootH-edge))/edge).coerceIn(0f,1f)
    else->0f}}}
  .graphicsLayer{
   val a=abs(progress)
   scaleX=1f-a*0.06f;scaleY=1f-a*0.06f;alpha=1f-a*0.20f
   rotationX=progress*18f;cameraDistance=12f*density}}
@Composable fun SimTextField(value:String,onValueChange:(String)->Unit,
 modifier:Modifier=Modifier,label:(@Composable ()->Unit)?=null,
 singleLine:Boolean=false,minLines:Int=1,maxLines:Int=if(singleLine)1 else Int.MAX_VALUE,
enabled:Boolean=true,center:Boolean=false){
 // YumaTextField: radius 16, wadah kartu opak, border fokus primary,
 // label/placeholder sekunder, disabled alpha .38.
 OutlinedTextField(value,onValueChange,modifier.graphicsLayer{
   alpha=if(enabled)1f else .38f},label=label,singleLine=singleLine,
  minLines=minLines,maxLines=maxLines,enabled=enabled,
textStyle=MaterialTheme.typography.bodyLarge.copy(textAlign=if(center)androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start),
shape=ShapeCard,
  // Wadah kolom teks ikut tombol Material Pemburaman: blur nyala = tembus
  // samar seperti kaca lain, blur mati = pekat seperti permukaan polos.
  colors=OutlinedTextFieldDefaults.colors(
   focusedContainerColor=MaterialTheme.colorScheme.surfaceContainerHigh.copy(
    alpha=if(LocalMaterialBlur.current).72f else .97f),
   unfocusedContainerColor=MaterialTheme.colorScheme.surfaceContainerHigh.copy(
    alpha=if(LocalMaterialBlur.current).55f else .97f),
   disabledContainerColor=MaterialTheme.colorScheme.surfaceContainerHigh.copy(
    alpha=if(LocalMaterialBlur.current).38f else .60f),
   focusedBorderColor=MaterialTheme.colorScheme.primary,
   unfocusedBorderColor=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.55f),
   focusedTextColor=MaterialTheme.colorScheme.onSurface,
   unfocusedTextColor=MaterialTheme.colorScheme.onSurface,
   focusedPlaceholderColor=MaterialTheme.colorScheme.onSurfaceVariant,
   unfocusedPlaceholderColor=MaterialTheme.colorScheme.onSurfaceVariant,
   focusedLabelColor=MaterialTheme.colorScheme.primary,
   unfocusedLabelColor=MaterialTheme.colorScheme.onSurfaceVariant))}
@Composable fun YumaRollingTime(text:String,
 style:androidx.compose.ui.text.TextStyle=MaterialTheme.typography.bodySmall,
 color:Color=Color.White.copy(alpha=.85f),fontWeight:FontWeight=FontWeight.SemiBold){
 // YumaRollingText: digit berubah meluncur 220ms, karakter lain diam.
 Row(verticalAlignment=Alignment.CenterVertically){
  text.forEachIndexed{index,char->key(index){
   if(char.isDigit())AnimatedContent(targetState=char,transitionSpec={
     val dir=if(targetState>initialState)1 else -1
     (slideInVertically(tween(220,easing=FastOutSlowInEasing)){dir*it}+
      fadeIn(tween(180))) togetherWith
      (slideOutVertically(tween(220,easing=FastOutSlowInEasing)){-dir*it}+
       fadeOut(tween(140))) using SizeTransform(clip=true)},
    label="yumaRollingDigit"){target->
    Text(target.toString(),style=style.copy(fontFeatureSettings="tnum"),
     color=color,fontWeight=fontWeight,maxLines=1)}
   else Text(char.toString(),style=style,color=color,
    fontWeight=fontWeight,maxLines=1)}}}}
@Composable fun YumaShimmerLines(modifier:Modifier=Modifier,lines:Int=3){
 // Shimmer Yuma untuk state loading yang sudah ada saja.
 val transition=rememberInfiniteTransition(label="yumaShimmer")
 val shift by transition.animateFloat(-1f,1f,infiniteRepeatable(
  tween(1200,easing=LinearEasing),RepeatMode.Restart),label="yumaShimmerShift")
 Column(modifier,verticalArrangement=Arrangement.spacedBy(10.dp)){
  repeat(lines){i->
   Box(Modifier.fillMaxWidth(when(i%3){0->.92f;1->.76f;else->.58f})
    .height(16.dp).clip(ShapePill).background(Brush.horizontalGradient(
     listOf(Color.White.copy(alpha=.10f),Color.White.copy(alpha=.28f),
      Color.White.copy(alpha=.10f)),
     startX=shift*420f,endX=shift*420f+420f)))}}}


// Sheet ngambang (pengganti semua AlertDialog). Token margin/radius/handle/
// scrim/spring diadaptasi dari YumaPopupSheet YumaPlayer oleh MuwMix
// (https://github.com/MuwMx/YumaPlayer, GPL-3.0); bukan salinan modulnya.
val DiscHoleShape=GenericShape{size,_->
 val d=size.minDimension*0.082f
 addOval(androidx.compose.ui.geometry.Rect(0f,0f,size.width,size.height))
 addOval(androidx.compose.ui.geometry.Rect((size.width-d)/2f,(size.height-d)/2f,(size.width+d)/2f,(size.height+d)/2f))
 fillType=PathFillType.EvenOdd}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun FloatSheet(title:String,onClose:()->Unit,full:Boolean=false,heightFraction:Float=0.72f,maxH:Int=PanelMaxH,compact:Boolean=false,showClose:Boolean=true,center:Boolean=false,shape:RoundedCornerShape=ShapePanel,solid:Boolean=false,trailing:(@Composable ()->Unit)?=null,content:@Composable ColumnScope.()->Unit){
 // Panel: margin 12 di atas navigation bar, radius 36, handle 40x4,
 // padding isi 12, tint pekat .94 lewat token glass tanpa scrim,
 // spring .92/340, tutup kalau ditarik lewat 35% tinggi panel.
 // Dialog layar penuh: lebar tidak kekunci induk kecil (tombol titik tiga dll).
 Dialog(onDismissRequest=onClose,properties=DialogProperties(
  usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
 rememberNoDimWindow()
 // Sheet masuk meluncur dari bawah, tarik turun ngikut jari 1:1 buat tutup.
 var sheetOff by remember{mutableFloatStateOf(if(center)0f else 900f)};var sheetAlpha by remember{mutableFloatStateOf(if(center)0f else 1f)}
 var sheetH by remember{mutableFloatStateOf(0f)}
 val sheetScope=rememberCoroutineScope()
 var sheetJob by remember{mutableStateOf<Job?>(null)}
 LaunchedEffect(Unit){if(center)Animatable(sheetAlpha).animateTo(1f,tween(240)){sheetAlpha=value} else Animatable(sheetOff).animateTo(0f,
  spring(dampingRatio=0.92f,stiffness=340f)){sheetOff=value}}
 fun sheetDismiss(){if(center){onClose();return};sheetJob?.cancel();sheetJob=sheetScope.launch{
  Animatable(sheetOff).animateTo(900f,
   spring(dampingRatio=0.92f,stiffness=340f)){sheetOff=value}
  onClose()}}
 val sheetDrag=if(center)Modifier else Modifier.pointerInput(Unit){detectVerticalDragGestures(
  onDragStart={sheetJob?.cancel()},
  onDragEnd={if(sheetOff>maxOf(140f,sheetH*0.35f))sheetDismiss() else {sheetJob?.cancel()
   sheetJob=sheetScope.launch{Animatable(sheetOff).animateTo(0f,
    spring(dampingRatio=0.92f,stiffness=340f)){sheetOff=value}}}},
  onDragCancel={sheetJob?.cancel();sheetJob=sheetScope.launch{
   Animatable(sheetOff).animateTo(0f,spring(dampingRatio=0.92f,stiffness=340f)){sheetOff=value}}})
  {change,d->change.consume();sheetOff=(sheetOff+d).coerceAtLeast(0f)}}
 // Area luar panel transparan: konten belakang tetap terang, tapi tetap
 // bisa diketuk buat menutup.
 Box(Modifier.fillMaxSize().then(if(solid)Modifier.background(Color.Black.copy(alpha=.38f)) else Modifier).noRippleClick{sheetDismiss()}){
  Column(Modifier.align(if(center)Alignment.Center else Alignment.BottomCenter)
   .graphicsLayer{alpha=sheetAlpha;val s=0.94f+0.06f*sheetAlpha;scaleX=s;scaleY=s}.offset{IntOffset(0,sheetOff.roundToInt())}
   // Kapsul glass presisi seperti miniplayer: margin 12 di atas navigation
   // bar, radius 36, rim hairline, tinggi mengikuti isi.
   .then(if(center)Modifier else Modifier.navigationBarsPadding())
   .padding(start=PanelMargin,end=PanelMargin,bottom=if(center)0.dp else PanelMargin)
   .widthIn(max=if(center)360.dp else PanelMaxW).fillMaxWidth()
   .then(if(full)Modifier.fillMaxHeight(heightFraction) else Modifier.heightIn(max=maxH.dp))
   .onSizeChanged{sheetH=it.height.toFloat()}
   .shadow(12.dp,shape)
.clip(shape)
.then(if(solid)Modifier.background(MaterialTheme.colorScheme.surface,shape).border(0.5.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f),shape) else Modifier.panelBg(shape))
   .noRippleClick(enabled=false){}){
   Box(Modifier.align(Alignment.CenterHorizontally).then(sheetDrag)
    .padding(top=12.dp,bottom=10.dp)
    .width(PanelHandleW).height(PanelHandleH).clip(ShapePill)
    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f)))
   if(title.isNotEmpty()||trailing!=null||showClose)Row(Modifier.then(sheetDrag).padding(start=PanelPad,end=PanelPad,bottom=10.dp),verticalAlignment=Alignment.CenterVertically){

    Text(title,fontWeight=FontWeight.ExtraBold,style=if(compact)MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f),
     maxLines=1,overflow=TextOverflow.Ellipsis)
    if(trailing!=null)trailing()
    if(showClose)CircleBtn(Icons.Filled.Close,label="Tutup"){onClose()}}
   Column(Modifier.padding(horizontal=if(compact)PanelPadCompact else PanelPad)
    .then(if(full)Modifier.fillMaxHeight() else Modifier.heightIn(max=(maxH-120).dp).verticalScroll(rememberScrollState())),
    content=content)
   Spacer(Modifier.height(if(center)8.dp else 16.dp))}}}}
// Baris menu gaya item segmented YumaPlayer (MuwMix, GPL-3.0):
// kartu radius 18, celah 3, padding 18/14, ikon 24, jarak ikon-teks 16.
@Composable fun MenuRow(icon:androidx.compose.ui.graphics.vector.ImageVector,label:String,
 color:Color=MaterialTheme.colorScheme.onSurfaceVariant,enabled:Boolean=true,
 compact:Boolean=false,bottomPad:Dp=8.dp,
 trailing:(@Composable ()->Unit)?=null,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().padding(bottom=bottomPad)
  .clip(RoundedCornerShape(18.dp))
  .glassBg(RoundedCornerShape(18.dp),useHaze=false,subtle=true)
  .graphicsLayer{alpha=if(enabled)1f else .55f}
  .noRippleClick(enabled=enabled){onClick()}
  .padding(horizontal=if(compact)14.dp else 16.dp,vertical=if(compact)10.dp else 12.dp),
  verticalAlignment=Alignment.CenterVertically){
  Icon(icon,null,tint=if(enabled)color else color.copy(alpha=.38f),modifier=Modifier.size(if(compact)22.dp else 24.dp))
  Spacer(Modifier.width(if(compact)14.dp else 16.dp))
  Text(label,Modifier.weight(1f),style=if(compact)MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,
   color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.38f),
   maxLines=1,overflow=TextOverflow.Ellipsis)
  if(trailing!=null)trailing() else Icon(Icons.Outlined.ChevronRight,null,
   tint=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f),
   modifier=Modifier.size(20.dp))}}
@Composable fun MenuRow(res:Int,label:String,
 color:Color=MaterialTheme.colorScheme.onSurfaceVariant,enabled:Boolean=true,
 compact:Boolean=false,trailing:(@Composable ()->Unit)?=null,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().padding(bottom=8.dp)
  .clip(RoundedCornerShape(18.dp))
  .glassBg(RoundedCornerShape(18.dp),useHaze=false,subtle=true)
  .graphicsLayer{alpha=if(enabled)1f else .55f}
  .noRippleClick(enabled=enabled){onClick()}
  .padding(horizontal=if(compact)14.dp else 16.dp,vertical=if(compact)10.dp else 12.dp),
  verticalAlignment=Alignment.CenterVertically){
  // Ikon Yuma di dalam lingkaran glass kecil (token yang sama).
  Box(Modifier.size(if(compact)36.dp else 40.dp).clip(CircleShape)
   .glassBg(CircleShape,useHaze=false,subtle=true),
   contentAlignment=Alignment.Center){
   YumaIcon(res,if(enabled)color else color.copy(alpha=.38f),if(compact)20.dp else 22.dp)}
  Spacer(Modifier.width(if(compact)12.dp else 14.dp))
  Text(label,Modifier.weight(1f),style=if(compact)MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
   fontWeight=FontWeight.SemiBold,
   color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.38f),
   maxLines=1,overflow=TextOverflow.Ellipsis)
  if(trailing!=null)trailing() else Icon(Icons.Outlined.ChevronRight,null,
   tint=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f),
   modifier=Modifier.size(20.dp))}}
@Composable fun RadioRow(label:String,active:Boolean,sub:String?=null,onClick:()->Unit){
 val accent=MaterialTheme.colorScheme.primary
 Row(Modifier.fillMaxWidth().padding(bottom=8.dp).heightIn(min=56.dp).clip(RoundedCornerShape(18.dp))
  .glassBg(RoundedCornerShape(18.dp),useHaze=false,subtle=true)
  .background(if(active)accent.copy(alpha=.20f) else Color.Transparent,RoundedCornerShape(18.dp))
  .border(0.5.dp,if(active)accent.copy(alpha=.55f) else Color.Transparent,RoundedCornerShape(18.dp))
  .noRippleClick{onClick()}.padding(horizontal=16.dp,vertical=12.dp),
  verticalAlignment=Alignment.CenterVertically){
  // YumaSelectionIndicators radio: 22, border 1.5, titik dalam 10.
  Box(Modifier.size(22.dp).clip(CircleShape)
   .border(1.5.dp,if(active)accent else MaterialTheme.colorScheme.outlineVariant,CircleShape),
   contentAlignment=Alignment.Center){
   if(active)Box(Modifier.size(10.dp).clip(CircleShape).background(accent))}
  Spacer(Modifier.width(16.dp))
  Column(Modifier.weight(1f)){
   Text(label,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.SemiBold)
   if(sub!=null)Text(sub,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines=1,overflow=TextOverflow.Ellipsis)}}}
@Composable fun SegmentedRow(options:List<String>,selected:String,enabled:Boolean=true,onPick:(String)->Unit){
 val accent=MaterialTheme.colorScheme.primary
 // Jarak bawah 8dp sama dengan pill baris lain (SettingSwitch, ValueChips,
 // PrefSlider), jadi tidak ada kontrol yang nempel ke elemen berikutnya.
 Row(Modifier.fillMaxWidth().padding(bottom=8.dp).height(48.dp)
  .graphicsLayer{alpha=if(enabled)1f else .38f}
  .clip(ShapePill).glassBg(ShapePill,useHaze=false,subtle=true)
  .padding(4.dp),
  horizontalArrangement=Arrangement.spacedBy(4.dp)){
  options.forEach{opt->
   Box(Modifier.weight(1f).fillMaxHeight().clip(ShapePill)
    .background(if(selected==opt)accent else Color.Transparent)
    .noRippleClick(enabled=enabled,haptic=YumaHaptic.Segment){onPick(opt)},
    contentAlignment=Alignment.Center){
    Text(opt,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold,
     color=if(selected==opt)Color(0xFF171310) else MaterialTheme.colorScheme.onSurface.copy(alpha=.92f))}}}}
// Rel huruf kanan Album/Artis
// Popup pilihan kecil: panel glass pekat radius 24, lebar maks 240,
// nempel di bawah baris yang diketuk dan rata tepi kanan baris. Baris
// pilihan rapat (padding vertikal 10), ketuk di luar untuk menutup.
@Composable fun SmallChoicePopup(options:List<Pair<String,String>>,selected:String,
 anchor:Dp,above:Boolean=false,onPick:(String)->Unit,onDismiss:()->Unit){
 val density=androidx.compose.ui.platform.LocalDensity.current
 var popupH by remember{mutableIntStateOf(0)};Popup(alignment=Alignment.TopEnd,
  offset=IntOffset(0,if(above)-(popupH+with(density){6.dp.roundToPx()}) else with(density){(anchor+6.dp).roundToPx()}),
  onDismissRequest=onDismiss,
  properties=PopupProperties(focusable=true,dismissOnClickOutside=true,dismissOnBackPress=true)){
  Column(Modifier.widthIn(min=180.dp,max=240.dp).onSizeChanged{popupH=it.height}.graphicsLayer{alpha=if(above&&popupH==0)0f else 1f}
   .shadow(14.dp,RoundedCornerShape(24.dp))
   .clip(RoundedCornerShape(24.dp))
   .panelBg(RoundedCornerShape(24.dp))
   .padding(8.dp)){
   options.forEach{(id,label)->
    val sel=id==selected
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
     .then(if(sel)Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha=.20f)) else Modifier)
     .noRippleClick(haptic=YumaHaptic.Segment){onPick(id)}.padding(horizontal=12.dp,vertical=10.dp),
     verticalAlignment=Alignment.CenterVertically){
     Text(label,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,
      fontWeight=if(sel)FontWeight.ExtraBold else FontWeight.SemiBold,
      color=if(sel)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
      maxLines=1,overflow=TextOverflow.Ellipsis)
     if(sel)Icon(Icons.Filled.Check,null,Modifier.size(16.dp),
      tint=MaterialTheme.colorScheme.primary)}}}}
}
@Composable fun AlphaRail(letters:List<String>,present:Set<String>,onJump:(String)->Unit){
 // Rel huruf: ketuk atau geser di sepanjang rel loncat ke item pertama
 // berawalan huruf itu. Huruf tanpa item redup dan tidak bisa dipilih,
 // huruf aktif disorot aksen, area sentuh 28dp.
 var railH by remember{mutableIntStateOf(0)}
 var activeLetter by remember{mutableStateOf<String?>(null)}
 val haptics=LocalYumaHaptics.current
 fun pick(y:Float){
  if(railH<=0||letters.isEmpty())return
  val idx=((y/railH)*letters.size).toInt().coerceIn(0,letters.size-1)
  val l=letters[idx]
  if(l !in present)return
  if(activeLetter!=l)haptics.segmentTick()
  activeLetter=l;onJump(l)}
 Column(Modifier.width(28.dp).fillMaxHeight()
  .onSizeChanged{railH=it.height}
  .semantics{contentDescription="Rel huruf, ketuk atau seret untuk loncat"}
  .clip(ShapePill)
  .glassBg(ShapePill,useHaze=false,subtle=true)
  .pointerInput(letters,present){detectTapGestures{off->pick(off.y)}}
  .pointerInput(letters,present){detectVerticalDragGestures(
   onDragStart={pick(it.y)}){change,_->
   change.consume();pick(change.position.y)}}
  .padding(vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally,
  verticalArrangement=Arrangement.SpaceBetween){
  letters.forEach{l->
   val has=l in present
   Text(l,Modifier.padding(horizontal=2.dp,vertical=1.dp),
    style=MaterialTheme.typography.labelSmall,
    fontWeight=if(l==activeLetter)FontWeight.ExtraBold else FontWeight.Bold,
    color=when{
     l==activeLetter->MaterialTheme.colorScheme.primary
     has->MaterialTheme.colorScheme.onSurface.copy(alpha=.75f)
     else->MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.30f)})}}}
fun letterOf(name:String):String{val c=name.trim().firstOrNull()?.uppercaseChar()?:'#'
 return if(c in 'A'..'Z')c.toString() else "#"}
@Composable fun BulkBar(count:Int,all:Boolean,accent:Color,onClose:()->Unit,onAll:()->Unit,
 onPlay:()->Unit,onNext:()->Unit,onDelete:()->Unit){
 Column(Modifier.fillMaxWidth().padding(horizontal=16.dp).shadow(10.dp,RoundedCornerShape(28.dp))
  .clip(ShapeLarge).glassBg(ShapeLarge,useHaze=false)
  .border(0.5.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=.22f),RoundedCornerShape(28.dp))
  .padding(horizontal=16.dp,vertical=12.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){
   Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically){
    YumaRollingTime("$count",MaterialTheme.typography.titleSmall,
     MaterialTheme.colorScheme.onSurface,FontWeight.ExtraBold)
    Text(" dipilih",style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.ExtraBold)}
   Text(if(all)"Batalkan Semua" else "Pilih Semua",
    Modifier.clip(ShapeSmall).noRippleClick{onAll()}.padding(horizontal=8.dp,vertical=7.dp),
    style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Bold,color=accent)
   Box(Modifier.size(48.dp).noRippleClick(label="Tutup pilihan"){onClose()},
    contentAlignment=Alignment.Center){
    Icon(Icons.Outlined.Close,null,Modifier.size(19.dp),
     tint=MaterialTheme.colorScheme.onSurfaceVariant)}}
  Spacer(Modifier.height(10.dp))
  Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
   listOf(Triple("Putar",Icons.Outlined.PlayArrow,accent) to onPlay,
    Triple("Berikutnya",Icons.Outlined.PlaylistPlay,MaterialTheme.colorScheme.surfaceContainer) to onNext,
    Triple("Hapus",Icons.Outlined.Delete,MaterialTheme.colorScheme.surfaceContainer) to onDelete)
    .forEach{(t,act)->
     Row(Modifier.weight(1f).heightIn(min=46.dp).clip(RoundedCornerShape(16.dp))
      .then(if(t.first=="Putar")Modifier.background(accent,RoundedCornerShape(16.dp))
       else Modifier.glassBg(RoundedCornerShape(16.dp),useHaze=false,subtle=true))
      .graphicsLayer{alpha=if(count>0)1f else .38f}
      .noRippleClick(enabled=count>0){act()}.padding(vertical=12.dp,horizontal=8.dp),
      horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
      Icon(t.second,null,Modifier.size(17.dp),
       tint=when{t.first=="Putar"->if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White
        t.first=="Hapus"->Color(0xFFFF8A80);else->MaterialTheme.colorScheme.onSurface})
      Spacer(Modifier.width(7.dp))
      Text(t.first,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.ExtraBold,
       color=when{t.first=="Putar"->if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White
        t.first=="Hapus"->Color(0xFFFF8A80);else->MaterialTheme.colorScheme.onSurface})}}}}
}
@Composable fun BassPreKeras(settings:Settings,accent:Color,onSettings:(Settings)->Unit){Column(verticalArrangement=Arrangement.spacedBy(2.dp)){Row{Text("Bass Boost",Modifier.weight(1f),fontWeight=FontWeight.SemiBold);Text("%d%%".format(settings.bass.toInt()))};ThinSlider(settings.bass,{onSettings(settings.copy(bass=it))},accent,Modifier.fillMaxWidth(),0f,100f);Row{Text("Pre-Amp",Modifier.weight(1f),fontWeight=FontWeight.SemiBold);Text("%+.1f dB".format(settings.preamp))};ThinSlider(settings.preamp,{onSettings(settings.copy(preamp=it))},accent,Modifier.fillMaxWidth(),-12f,12f);Row{Text("Keras suara",Modifier.weight(1f),fontWeight=FontWeight.SemiBold);Text("%+.1f dB".format(settings.loudnessDb))};ThinSlider(settings.loudnessDb,{onSettings(settings.copy(loudnessDb=kotlin.math.round(it*2f)/2f))},accent,Modifier.fillMaxWidth(),0f,10f)}} @Composable fun AllEqPanel(ctx:Context,prefs:SharedPreferences,settings:Settings,accent:Color,onSettings:(Settings)->Unit){ val presets=listOf("FLAT" to listOf(0f,0f,0f,0f,0f,0f,0f,0f,0f,0f),"BASS" to listOf(6f,5f,3f,1f,0f,0f,0f,0f,1f,2f),"VOCAL" to listOf(-2f,-1f,0f,2f,4f,4f,3f,2f,1f,0f),"CLUB" to listOf(5f,4f,2f,0f,-1f,0f,1f,2f,3f,4f),"ROCK" to listOf(4f,3f,1f,-1f,-1f,1f,2f,3f,4f,4f));   var presetName by remember{mutableStateOf("")}; var savedTick by remember{mutableStateOf(0)}; var showSavePreset by remember{mutableStateOf(false)}; var deletePresetName by remember{mutableStateOf<String?>(null)}; var shizukuTick by remember{mutableStateOf(0)};LaunchedEffect(Unit){while(true){delay(1000);shizukuTick++}}; Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp).clip(ShapeLarge).glassBg(ShapeLarge,useHaze=false,subtle=true).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){ val saved=remember(savedTick){(prefs.getString("allEqPresets","")?:"").split(";").filter{it.isNotBlank()}};Row(Modifier.fillMaxWidth().padding(bottom=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){presets.forEach{(name,gains)->val on=gains==settings.eqGains;Box(Modifier.clip(ShapePill).background(if(on)accent else MaterialTheme.colorScheme.onSurface.copy(alpha=.07f)).border(1.dp,if(on)accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha=.32f),ShapePill).noRippleClick{onSettings(settings.copy(eqOn=true,autoEqOn=false,eqBands=10,eqGains=gains))}.padding(horizontal=14.dp,vertical=9.dp)){Text(name,color=if(on)Color.White else MaterialTheme.colorScheme.onSurface,fontSize=12.sp,fontWeight=FontWeight.Bold)}};saved.forEach{entry->val parts=entry.split("|");val on=parts.getOrNull(1)?.split(",")?.mapNotNull{it.toFloatOrNull()}==settings.eqGains;Box(Modifier.clip(ShapePill).background(if(on)accent else MaterialTheme.colorScheme.onSurface.copy(alpha=.07f)).border(1.dp,if(on)accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha=.32f),ShapePill).noRippleClick(onLongClick={deletePresetName=entry}){if(parts.size>=5)onSettings(settings.copy(eqOn=true,autoEqOn=false,eqBands=10,eqGains=parts[1].split(",").map{it.toFloatOrNull()?:0f},bass=parts[2].toFloatOrNull()?:settings.bass,preamp=parts[3].toFloatOrNull()?:settings.preamp,smartBassLevel=parts[4].toFloatOrNull()?:50f,smartDynamicBass=(parts[4].toFloatOrNull()?:0f)>0f))}.padding(horizontal=14.dp,vertical=9.dp)){Text(parts[0],color=if(on)Color.White else MaterialTheme.colorScheme.onSurface,fontSize=12.sp,fontWeight=FontWeight.Bold,maxLines=1)}}};Box(Modifier.clip(ShapePill).background(accent).border(1.dp,accent,ShapePill).noRippleClick{showSavePreset=true}.padding(horizontal=14.dp,vertical=9.dp)){Text("Simpan",color=Color.White,fontSize=12.sp,fontWeight=FontWeight.Bold)}}; androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(110.dp)){ val pts=(0 until 10).map{i->androidx.compose.ui.geometry.Offset(size.width*i/9f,size.height/2f-(settings.eqGains.getOrElse(i){0f}.coerceIn(-12f,12f)/12f)*(size.height/2f-8f))}; drawLine(Color.Gray.copy(alpha=0.4f),androidx.compose.ui.geometry.Offset(0f,size.height/2f),androidx.compose.ui.geometry.Offset(size.width,size.height/2f),strokeWidth=2f); for(i in 0 until pts.lastIndex)drawLine(accent,pts[i],pts[i+1],strokeWidth=4f); pts.forEach{drawCircle(accent,radius=7f,center=it)} }; Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){listOf("31","62","125","250","500","1k","2k","4k","8k","16k").forEach{Text(it,fontSize=9.sp,color=Color.Gray)}}; BassPreKeras(settings,accent,onSettings); Row{Text("Smart Dynamic Bass",Modifier.weight(1f),fontWeight=FontWeight.SemiBold);Text("${(if(settings.smartDynamicBass)settings.smartBassLevel else 0f).toInt()}%")}; ThinSlider(if(settings.smartDynamicBass)settings.smartBassLevel else 0f,{onSettings(settings.copy(smartBassLevel=it,smartDynamicBass=it>0f))},accent,Modifier.fillMaxWidth(),0f,100f); if(settings.viper){var firMenu by remember{mutableStateOf(false)};val firPresets=listOf("studio" to "Studio","hall" to "Hall","club" to "Club","vocal" to "Vocal");Box{OutlinedButton(onClick={firMenu=true},shape=ShapePill){Text("Preset FIR: "+(firPresets.firstOrNull{it.first==settings.viperFir}?.second?:"Studio")+" \u25BE",fontWeight=FontWeight.Bold)};DropdownMenu(expanded=firMenu,onDismissRequest={firMenu=false}){firPresets.forEach{(id,label)->DropdownMenuItem(text={Text(label)},onClick={firMenu=false;onSettings(settings.copy(viperFir=id))})}}};Text("Bass \u2022 Clarity \u2022 Surround \u2022 Dynamic System \u2014 diolah di DSP Rust, tanpa Shizuku/root.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};Row(verticalAlignment=Alignment.CenterVertically){Text("M lizer",Modifier.weight(1f),fontWeight=FontWeight.SemiBold);Text("${settings.virt.toInt()}",fontWeight=FontWeight.Bold,color=accent)};ThinSlider(settings.virt,{onSettings(settings.copy(virt=it))},accent,Modifier.fillMaxWidth(),0f,100f); Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).glassBg(RoundedCornerShape(18.dp),useHaze=false,subtle=true).then(if(AbBypassUi.holding)Modifier.background(accent.copy(alpha=0.25f))else Modifier).pointerInput(Unit){detectTapGestures(onPress={AbBypassUi.holding=true;SystemWide.setBypass(true);Garam.setBypass(true);AudioFx.setBypass(true);try{tryAwaitRelease()}finally{AbBypassUi.holding=false;SystemWide.setBypass(false);Garam.setBypass(false);AudioFx.setBypass(false)}})}.padding(vertical=14.dp),contentAlignment=Alignment.Center){Text(if(AbBypassUi.holding)"Bypass aktif — tanpa MEQ (lepas untuk balik)"else "Tahan untuk A/B: dengar tanpa MEQ",fontWeight=FontWeight.SemiBold)}; if(showSavePreset)FloatSheet("",{showSavePreset=false},compact=true,showClose=false,center=true){OutlinedTextField(presetName,{presetName=it},Modifier.fillMaxWidth(),label={Text("Nama preset")},singleLine=true);Spacer(Modifier.height(12.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={showSavePreset=false},Modifier.weight(1f),shape=ShapePill){Text("Batal")};Button(onClick={val n=presetName.trim().replace("|","").replace(";","");if(n.isNotEmpty()){val entry=n+"|"+settings.eqGains.joinToString(",")+"|"+settings.bass+"|"+settings.preamp+"|"+settings.smartBassLevel;val old=prefs.getString("allEqPresets","")?:"";val kept=old.split(";").filter{it.isNotBlank()&&!it.startsWith(n+"|")};prefs.edit().putString("allEqPresets",(kept+entry).joinToString(";")).apply();presetName="";savedTick++;showSavePreset=false}},enabled=presetName.isNotBlank(),modifier=Modifier.weight(1f),shape=ShapePill){Text("Simpan")}}}; deletePresetName?.let{entry->FloatSheet("",{deletePresetName=null},compact=true,showClose=false,center=true){Text("Hapus preset "+entry.split("|")[0]+"?",fontSize=15.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(12.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={deletePresetName=null},Modifier.weight(1f),shape=ShapePill){Text("Batal")};Button(onClick={prefs.edit().putString("allEqPresets",saved.filter{it!=entry}.joinToString(";")).apply();savedTick++;deletePresetName=null},Modifier.weight(1f),shape=ShapePill){Text("Hapus")}}}} } } @Composable fun SettingSwitch(label:String,value:Boolean,enabled:Boolean=true,onChange:(Boolean)->Unit){
 // Pola screenshot Tampilan Yuma: ikon kotak peach, kartu segmented
 // radius 20 cokelat gelap, switch pil thumb aksen. Tanpa fitur baru.
 Row(Modifier.fillMaxWidth().padding(bottom=8.dp).heightIn(min=60.dp)
  .clip(RoundedCornerShape(20.dp))
  .glassBg(RoundedCornerShape(20.dp),useHaze=false,subtle=true)
  .padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
  PrefIconBox(prefIcon(label));Spacer(Modifier.width(12.dp))
  Text(label,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),
   fontWeight=FontWeight.SemiBold,
   color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
  Spacer(Modifier.width(12.dp));SimSwitch(value,onChange,enabled)}}
@Composable fun LabelRow(text:String,top:Dp=0.dp){
 // Label baris tanpa ikon: rata kiri sama padding card, 16sp seperti baris lain.
 Row(Modifier.fillMaxWidth().padding(top=top,bottom=8.dp).heightIn(min=32.dp),
  verticalAlignment=Alignment.CenterVertically){
  Text(text,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),
   fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)}}

@Composable fun RowSwitch(label:String,value:Boolean,enabled:Boolean=true,onChange:(Boolean)->Unit){
 // Baris switch tanpa kotak kaca sendiri: ikon 40dp bulat glass, label 16sp,
 // switch yang sama dengan baris lain. Area sentuh 48dp.
 Row(Modifier.fillMaxWidth().padding(bottom=8.dp).heightIn(min=48.dp),
  verticalAlignment=Alignment.CenterVertically){
  PrefIconBox(prefIcon(label));Spacer(Modifier.width(12.dp))
  Text(label,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),
   fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis,
   color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
  Spacer(Modifier.width(12.dp));SimSwitch(value,onChange,enabled)}}

@Composable fun PrefRowSwitch(prefs:SharedPreferences,key:String,label:String,def:Boolean=false){
 var v by remember(key){mutableStateOf(prefs.getBoolean(key,def))}
 RowSwitch(label,v){v=it;prefs.edit().putBoolean(key,it).apply()}}

@Composable fun PrefSwitch(prefs:SharedPreferences,key:String,label:String,def:Boolean=false){
 var v by remember(key){mutableStateOf(prefs.getBoolean(key,def))}
 SettingSwitch(label,v){v=it;prefs.edit().putBoolean(key,it).apply()}}

@Composable fun Cover(song:Song?,modifier:Modifier,round:Dp=12.dp,showCover:Boolean=true,px:Int=192,
 colorFilter:androidx.compose.ui.graphics.ColorFilter?=null){
 val ctx=LocalContext.current
 val key=song?.let{coverKey(it,px)}
 val base=key?.substringBeforeLast('-')
 // Bucket mana pun yang sudah ada dipakai dulu: decode sekali per album,
 // thumbnail kecil tidak decode ulang kalau versi besar sudah di cache.
 val cached=key?.let{CoverCache.map[it]?:CoverCache.map["$base-192"]?:CoverCache.map["$base-384"]?:CoverCache.map["$base-1024"]}
 var bmp by remember(key){mutableStateOf<ImageBitmap?>(null)}
 val shown=bmp?:cached
 LaunchedEffect(key,showCover,CoverCache.version){
  if(song==null||key==null||!showCover||CoverCache.map.containsKey(key))return@LaunchedEffect
  var tries=0
  while(tries<2){
  if(CoverCache.map.containsKey(key))break
  val lastMiss=CoverCache.missingAt[base?:""]?:0L
  if(System.currentTimeMillis()-lastMiss<600_000)break
  if(!CoverCache.inflight.add(key)){delay(300);continue}
  tries++
  CoverCache.gate.acquire()
  try{
   // Coil 3: cache memori + disk, downsampling sesuai bucket ukuran tampil.
   val b=withContext(Dispatchers.IO){Covers.bitmap(ctx,song,coverBucket(px))}
   if(b!=null){val ib=b.asImageBitmap();CoverCache.put(key,ib);bmp=ib}
   else if(base!=null)CoverCache.missingAt[base]=System.currentTimeMillis()
  }finally{CoverCache.gate.release();CoverCache.inflight.remove(key)}
  if(CoverCache.map.containsKey(key))break
  delay(2_000)}
 }
 Box(modifier.clip(RoundedCornerShape(round)).background(MaterialTheme.colorScheme.surfaceContainer)
  .border(0.5.dp,Color.White.copy(alpha=.14f),RoundedCornerShape(round)),
  contentAlignment=Alignment.Center){
  if(shown!=null&&showCover)Image(shown,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,
   colorFilter=colorFilter)
  else YumaIcon(R.drawable.yuma_music_note,MaterialTheme.colorScheme.onSurfaceVariant,
   0.dp,Modifier.fillMaxSize(0.45f))
 }
}
@Composable fun CoverSize(song:Song?,size:Dp,round:Dp=12.dp,showCover:Boolean=true)=Cover(song,Modifier.size(size),round,showCover,(size.value*3).toInt().coerceIn(128,512))

// ---------- Layar utama: drawer, header sebaris, routing ----------
@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable fun MainScreen(ctx:Context,prefs:SharedPreferences,songs:List<Song>,granted:Boolean,onRequestPerm:()->Unit,
 current:Song?,queue:List<Song>,currentIndex:Int,playing:Boolean,pos:State<Long>,dur:State<Long>,accent:Color,
 settings:Settings,onSettings:(Settings)->Unit,actions:Actions,sleepEnd:Long,sleepEndOfTrack:Boolean,player:ExoPlayer){
 val haptics=LocalYumaHaptics.current
 var cat by remember{mutableStateOf("songs")}
 var query by remember{mutableStateOf("")};var searching by remember{mutableStateOf(false)}
 var showSort by remember{mutableStateOf(false)}
 var showPlayer by remember{mutableStateOf(false)}
 var autoOpenDone by remember{mutableStateOf(false)}
 LaunchedEffect(current?.id){if(!autoOpenDone&&current!=null){autoOpenDone=true;if(prefs.getBoolean("bukaPemutarMulai",false))showPlayer=true}}
 var showQueue by remember{mutableStateOf(false)}
 val queueState=rememberLazyListState()
 LaunchedEffect(showQueue,currentIndex,queue.size){if(showQueue&&currentIndex in queue.indices)queueState.scrollToItem(currentIndex)}
 var detailStack by remember{mutableStateOf<List<Pair<String,String>>>(emptyList())}
 val detail=detailStack.lastOrNull()
 fun openDetail(type:String,value:String){detailStack=detailStack+(type to value)}
 var drawerOpen by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 LaunchedEffect(current?.id){
  val cur=current?:return@LaunchedEffect
  withContext(Dispatchers.IO){
   loadLyricDocCached(ctx,cur)
   queue.getOrNull(currentIndex+1)?.let{loadLyricDocCached(ctx,it)}}}
 var handledOpenTick by remember{mutableIntStateOf(0)}
 LaunchedEffect(PlayerOpenRequest.tick,current?.id){
  val t=PlayerOpenRequest.tick
  if(t>handledOpenTick&&current!=null){handledOpenTick=t;showQueue=false;drawerOpen=false;showPlayer=true}}
 val snackbar=remember{SnackbarHostState()}
 var dataTick by remember{mutableIntStateOf(0)}
 var hidden by remember(dataTick){mutableStateOf(LibraryStore.hidden())}
 var playlists by remember(dataTick){mutableStateOf(loadPlaylists(prefs))}
 fun savePlaylists(list:List<Playlist>){playlists=list;storePlaylists(prefs,list)}
 fun saveHidden(set:Set<String>){hidden=set;LibraryStore.saveHidden(set)}
 var songsToAdd by remember{mutableStateOf<List<Song>?>(null)}
 var songInfo by remember{mutableStateOf<Song?>(null)}
 var songDelete by remember{mutableStateOf<Song?>(null)}
 var settingsSection by remember{mutableStateOf("home")}
 // Engine kategori sendiri (cat="aurora"), bukan bagian Settings.
 // Asal sebelum masuk Engine dari drawer (cat, section, detail), buat tombol kembali
 var auroraReturn by remember{mutableStateOf<Triple<String,String,List<Pair<String,String>>>?>(null)}
 fun settingsBack(){settingsSection="home"}
 fun engineBack(){val r=auroraReturn
  if(r!=null){cat=r.first;settingsSection=r.second;detailStack=r.third;auroraReturn=null}
  else cat="songs"}
 var showViewSheet by remember{mutableStateOf(false)}
 var showArtistSort by remember{mutableStateOf(false)}
 var showCreatePlaylist by remember{mutableStateOf(false)}
 var pendingDelete by remember{mutableStateOf<List<Song>>(emptyList())}
 val deleteLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()){res->
  val list=pendingDelete;pendingDelete=emptyList()
  if(res.resultCode==Activity.RESULT_OK&&list.isNotEmpty()){
   list.forEach{actions.removeSongFromQueue(it.id)}
   val ids=list.map{it.id.toString()}.toSet()
   savePlaylists(playlists.map{it.copy(ids=it.ids-ids)})
   scope.launch{snackbar.showSnackbar("${list.size} berkas dihapus")}
   actions.rescan()
  }else scope.launch{snackbar.showSnackbar("Penghapusan dibatalkan")}
 }
 fun doDelete(list:List<Song>){
  if(list.isEmpty())return
  if(Build.VERSION.SDK_INT>=30){
   pendingDelete=list
   try{val pi=MediaStore.createDeleteRequest(ctx.contentResolver,list.map{it.uri})
    deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
   }catch(e:Exception){scope.launch{snackbar.showSnackbar("Gagal meminta hapus: ${e.message}")}}
  }else{
   scope.launch{var ok=0;withContext(Dispatchers.IO){list.forEach{
     try{if(ctx.contentResolver.delete(it.uri,null,null)>0)ok++}catch(e:Exception){}}}
    if(ok>0){list.forEach{actions.removeSongFromQueue(it.id)};actions.rescan()}
    snackbar.showSnackbar(if(ok>0)"$ok berkas dihapus" else "Gagal menghapus berkas")}}
 }
 val customFolders=remember(dataTick){prefs.getStringSet("customFolders",emptySet())!!.toSet()}
 val blockedFolders=remember(dataTick){prefs.getStringSet("blockedFolders",emptySet())!!.toSet()}
 val visible=remember(songs,hidden,settings.minDurSec,settings.scanMedia,blockedFolders,customFolders,query){
  songs.filter{it.id.toString() !in hidden&&it.duration>=settings.minDurSec*1000L&&
  (File(it.path).parentFile?.name?:"") !in blockedFolders&&
  (settings.scanMedia||customFolders.any{cf->it.path.startsWith(cf)})&&
  (query.isBlank()||it.title.contains(query,true)||it.artist.contains(query,true)||it.album.contains(query,true)||File(it.path).name.contains(query,true))}}
 val sorted=remember(visible,settings.sort){sortedSongs(visible,settings.sort)}
 fun songActions(removeFromPlaylist:((Song)->Unit)?=null)=SongActions(
  playNext={actions.playNext(it);scope.launch{snackbar.showSnackbar("Diputar selanjutnya: ${it.title}")}},
  addPlaylist={songsToAdd=listOf(it)},info={songInfo=it},
  hide={s->saveHidden(hidden+s.id.toString())
   scope.launch{val r=snackbar.showSnackbar("Disembunyikan: ${s.title}","Urungkan")
    if(r==SnackbarResult.ActionPerformed)saveHidden(hidden-s.id.toString())}},
  delete={songDelete=it},
  goAlbum={showQueue=false;showPlayer=false;searching=false;query="";openDetail("album",it.album)},
  goArtist={showQueue=false;showPlayer=false;searching=false;query="";openDetail("artist",it.artist)},
  removeFromPlaylist=removeFromPlaylist,
  bulkDelete={doDelete(it)})
 val importLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  if(uri!=null)scope.launch{
   val result=withContext(Dispatchers.IO){
    try{
     val lines=ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readLines()?:emptyList()
     var nm=lines.firstOrNull{it.startsWith("#PLAYLIST:")}?.removePrefix("#PLAYLIST:")?.trim()
      ?.ifBlank{null}?:("Impor "+java.text.SimpleDateFormat("dd MMM HH:mm",java.util.Locale("id")).format(java.util.Date()))
     var n=2;val base=nm;while(playlists.any{it.name==nm}){nm="$base $n";n++}
     val ids=lines.map{it.trim()}.filter{it.isNotBlank()&&!it.startsWith("#")}.mapNotNull{line->
      sorted.firstOrNull{it.path==line||File(it.path).name.equals(File(line).name,true)||
       it.title.equals(line,true)||"${it.artist} - ${it.title}".equals(line,true)||
       "${it.title} - ${it.artist}".equals(line,true)}?.id?.toString()}
     nm to ids.distinct()
    }catch(e:Exception){"Impor" to emptyList<String>()}}
   savePlaylists(playlists+Playlist(result.first,result.second))
   snackbar.showSnackbar("Impor ${result.first}: ${result.second.size} lagu cocok")}}
 BackHandler(enabled=drawerOpen||searching||detail!=null||(cat=="settings"&&settingsSection!="home")||cat!="songs"){
  when{drawerOpen->drawerOpen=false
   searching->{searching=false;query=""}
   detail!=null->detailStack=detailStack.dropLast(1)
   cat=="settings"&&settingsSection!="home"->settingsBack()
   cat=="aurora"->engineBack()
   else->cat="songs"}}
 val sheetProgState=remember{mutableFloatStateOf(0f)}
 val hazeState=remember{HazeState()}
 CompositionLocalProvider(LocalHazeState provides if(settings.materialBlur)hazeState else null){
 Box(Modifier.fillMaxSize()){
  // Background mengikuti sumber aksen: Sampul = FlowingLight,
  // Manual = seed, Sistem = warna sistem. Sumber blur Haze ada di
  // konten (daftar lagu dll) di bawah, bukan lapisan ini, supaya
  // baris di belakang pemutar mini kelihatan lewat kaca.
  Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)){
   // Background utama aplikasi: Galeri, DotGrid, atau Baso (YumaAmbientCanvas)
   // untuk semua layar daftar dan pengaturan. Dasar gelap, warna ikut
   // aksen cover/dynamic color, gerak pelan, dan tetap hidup walau lagu
   // dijeda karena ini latar layar, bukan bagian pemutar. Gelap = tidak
   // ada ambient, jalur lama (Flowing Light/seed) tetap seperti semula.
   val bgKey=when(settings.bgUtama){"Galeri","Sarang","Baso"->settings.bgUtama;else->"Polos"};Crossfade(targetState=bgKey,animationSpec=tween(900,easing=CubicBezierEasing(0.42f,0f,0.58f,1f)),label="bgUtama"){bgState-> Box(Modifier.fillMaxSize()){ if(bgState=="Galeri"||bgState=="Sarang"||bgState=="Baso"){
    if(bgState=="Galeri")GaleriBg(settings.galeriPath,settings.galeriBlur) else if(bgState=="Baso")BolaAcak(accent,jumlah=settings.basoCount,alfa=0.72f) else SarangTitikBg(accent,true,settings.dotDark)
    }
   else if(settings.materialBlur&&bgState!="Polos"){//v34:Blur on tidak mengubah Polos jadi ambient
    when(settings.accentSource){
     "manual"->SeedBlurBg(Color(settings.accentSeed))
     "system"->SeedBlurBg(accent)
     else->if(current!=null&&!showPlayer)FlowingLightBg(current,playing)
      else if(current==null)Box(Modifier.fillMaxSize().background(Brush.radialGradient(
       listOf(accent.copy(alpha=.35f),Color.Transparent),radius=1100f)))}
    // Scrim .58 di atas Flowing Light mematikan warna aksen. Gradient ini
    // menyisakan bagian atas tetap hidup dan menggelapkan bagian bawah.
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
     MaterialTheme.colorScheme.background.copy(alpha=.16f),
     MaterialTheme.colorScheme.background.copy(alpha=.34f),
     MaterialTheme.colorScheme.background.copy(alpha=.52f)))))}}}}
  // Drawer di belakang bg panel simulasi, konten geser utuh (lebar 168, radius 28); mini stay
  val screenW=androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
  val drawerW=minOf(168.dp,screenW*0.64f)
  val drawerAnim=remember{Animatable(0.dp,Dp.VectorConverter)}
  val density=androidx.compose.ui.platform.LocalDensity.current
  LaunchedEffect(drawerOpen){drawerAnim.animateTo(if(drawerOpen)drawerW else 0.dp,
   spring(dampingRatio=0.80f,stiffness=320f))}
  val drawerOff=drawerAnim.value
  // Drawer diclip persis lebar geser: tertutup konten total saat tutup, tidak ngintip/kena klik
  Box(Modifier.width(drawerOff).fillMaxHeight().clipToBounds()){
   Column(Modifier.width(drawerW).fillMaxHeight().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing).padding(start=6.dp,end=6.dp,top=14.dp,bottom=104.dp)){
   // Panel drawer sejajar burger: atas card = atas tombol burger (padding top 14 sama)
   // Ikon + id saja: warna per item tidak dipakai lagi (netral).
   val groups=listOf(
    listOf("songs" to Icons.Outlined.DiscFull,"albums" to Icons.Outlined.Album,
     "artists" to Icons.Outlined.Person,"folders" to Icons.Outlined.Folder,
     "playlists" to Icons.Outlined.QueueMusic),
    listOf("scan" to Icons.Outlined.Radar,"aurora" to Icons.Outlined.AutoAwesome,
     "settings" to Icons.Outlined.Settings))
   groups.forEachIndexed{gi,items->
    if(gi>0)Spacer(Modifier.height(14.dp))
    // Panel drawer glass custom, juga di mode Manual.
    Column(Modifier.fillMaxWidth()
     .clip(ShapeLarge)
     .glassBg(ShapeLarge,useHaze=false,subtle=true)//v33:drawer background full
     .padding(horizontal=4.dp,vertical=8.dp),
     verticalArrangement=Arrangement.spacedBy(3.dp)){

     items.forEach{(id,ic)->
      val active=detail==null&&cat==id
      Row(Modifier.fillMaxWidth().heightIn(min=48.dp).then(if(active)Modifier.clip(ShapeCard).glassBg(ShapeCard,useHaze=false,subtle=true) else Modifier.clip(ShapeCard))
       .noRippleClick{
        if(id=="aurora"&&cat!="aurora")
         auroraReturn=Triple(cat,settingsSection,detailStack)
        detailStack=emptyList();searching=false;query=""
        cat=id
        if(id!="aurora")auroraReturn=null
        if(id=="settings")settingsSection="home"
        drawerOpen=false}
       .padding(horizontal=6.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
       Box(Modifier.width(36.dp).height(36.dp),contentAlignment=Alignment.Center){
         
          
          
          
        // Aktif: cuma ikon dan teks yang ikut aksen, bentuk drawer tetap.
        val iconTint=if(active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant;val yumaRes=when(id){"songs"->if(active)R.drawable.yuma_ic_home else R.drawable.yuma_ic_home_outline;"albums"->R.drawable.yuma_album;"artists"->R.drawable.yuma_person;"playlists"->if(active)R.drawable.yuma_ic_library else R.drawable.yuma_ic_library_outline;"aurora"->R.drawable.yuma_graphic_eq else->0}
         
        if(yumaRes!=0)YumaIcon(yumaRes,iconTint,21.dp) else Icon(ic,null,tint=iconTint,modifier=Modifier.size(21.dp))}
       Spacer(Modifier.width(6.dp))
       Text(tr(settings.lang,if(id=="scan")"scanDrawer" else id),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium.copy(fontSize=13.sp),
        color=if(active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha=.85f),
        fontWeight=if(active)FontWeight.Bold else FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)}}}}
  }}
  Box(Modifier.offset(x=drawerOff).width(screenW).fillMaxHeight()
   .shadow(0.dp,RoundedCornerShape(topStart=24.dp,bottomStart=24.dp))
   .clip(RoundedCornerShape(topStart=if(drawerOpen)24.dp else 0.dp,bottomStart=if(drawerOpen)24.dp else 0.dp))
   .background(if(settings.materialBlur)Color.Transparent else MaterialTheme.colorScheme.background)
   // Konten = sumber Haze: pemutar mini menyampel daftar lagu di
   // belakangnya, jadi barisnya tembus blur lewat kapsul.
   .then(if(settings.materialBlur)Modifier.haze(hazeState) else Modifier)
   // Blokir klik tembus ke drawer di belakang konten (toggle tema/gelombang kena saat drawer tertutup)
   .clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){}){
   Column(Modifier.fillMaxSize().windowInsetsPadding(
    WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Start+WindowInsetsSides.End))){
    val inSettingsSub=cat=="settings"&&settingsSection!="home"&&detail==null
    val showBack=cat!="aurora"&&(detail!=null||inSettingsSub)
    // Header pill atas dibuang (Bos 23:22): tanpa bar/judul.
    // Toggle menu kiri atas tetap ada buat akses drawer (Bos 23:43),
    // glass lingkaran sama seperti tombol A/cari kanan atas.
    Row(Modifier.fillMaxWidth().padding(start=Edge,end=Edge,top=10.dp,bottom=8.dp),
     verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
     if(showBack)CircleBtn(Icons.Outlined.ArrowBack,label="Kembali"){
      when{detail!=null->detailStack=detailStack.dropLast(1)
       cat=="aurora"->engineBack()
       else->settingsBack()}}
     else CircleBtn(Icons.Outlined.Menu,label="Menu"){drawerOpen=!drawerOpen}
     val screenTitle=when{
      cat=="settings"->when(settingsSection){
       "display"->"Tampilan & Pemutar";"lirik"->"Lirik";"playback"->"Pemutaran"
       "backup"->"Backup & Pulihkan";"shizuku"->"Shizuku";else->"Pengaturan"}
      cat=="scan"->"Sumber Media"
      cat=="aurora"->"Engine"
      else->null}
     if(screenTitle!=null&&!searching)Text(screenTitle,Modifier.weight(1f).padding(start=12.dp),
      fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleLarge,
      maxLines=1,overflow=TextOverflow.Ellipsis)
     else if(!searching)Spacer(Modifier.weight(1f))
     if(detail==null&&(cat=="songs"||cat=="albums"||cat=="artists"))Box{
      Row(Modifier.height(TopBtn).widthIn(min=TopBtn)
       .clip(ShapePill).topBtnBg()
       .noRippleClick{when(cat){"songs"->showSort=true;"artists"->showArtistSort=!showArtistSort;else->showViewSheet=!showViewSheet}}
       .padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically,
       horizontalArrangement=Arrangement.Center){
       if(cat=="albums")Icon(Icons.Outlined.GridView,null,Modifier.size(17.dp))
       else Text("A",style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold)}
      // Popup pilihan kecil nempel di bawah bar atas, rata tepi kanan baris.
      if(showArtistSort&&cat=="artists")
       SmallChoicePopup(listOf("title" to "Judul","count" to "Jumlah"),
        settings.artistSort,TopBtn,
        onPick={id->onSettings(settings.copy(artistSort=id));showArtistSort=false},
        onDismiss={showArtistSort=false})
      // Album: popup kecil yang sama, isinya cuma jumlah kolom 2/3/4.
      if(showViewSheet&&cat=="albums")
       SmallChoicePopup(listOf("2" to "2","3" to "3","4" to "4"),
        settings.gridCols.toString(),TopBtn,
        onPick={id->onSettings(settings.copy(gridCols=id.toInt()));showViewSheet=false},
        onDismiss={showViewSheet=false})
     }
     if(searching){
      val focusReq=remember{FocusRequester()}
      LaunchedEffect(Unit){try{focusReq.requestFocus()}catch(e:Exception){}}
      Row(Modifier.weight(1f).height(TopBtn).clip(ShapePill).topBtnBg()
       .padding(horizontal=PanelPadCompact),
       verticalAlignment=Alignment.CenterVertically){
       YumaIcon(R.drawable.yuma_ic_search,MaterialTheme.colorScheme.onSurfaceVariant,22.dp)
       Spacer(Modifier.width(10.dp))
       BasicTextField(query,{query=it},Modifier.weight(1f).focusRequester(focusReq),singleLine=true,
        textStyle=MaterialTheme.typography.bodyLarge.copy(color=MaterialTheme.colorScheme.onSurface),
        decorationBox={inner->if(query.isEmpty())Text(
         when{detail?.first=="folder"||cat=="folders"->"Cari folder"
          detail?.first=="hidden"->"Cari lagu tersembunyi"
          else->"Cari lagu, artis, album"},
         color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyLarge,maxLines=1);inner()})}
     }
     val canSearch=detail!=null||cat !in listOf("settings","scan","aurora")
     if(canSearch)CircleBtn(res=if(searching)R.drawable.yuma_close else R.drawable.yuma_ic_search,
      label=if(searching)"Tutup pencarian" else "Cari"){
      searching=!searching;if(!searching)query=""}
    }
    // Konten dipotong persis di batas bar atas: tidak ada teks samar
    // tembus ke area bar, tidak ada pita blur di tepi.
    Box(Modifier.weight(1f).clipToBounds()){
     when{
      detail!=null->DetailScreen(detail,sorted,songs,hidden,playlists,current,playing,accent,settings,onSettings,actions,
        songActions(if(detail.first=="playlist")({s:Song->
          savePlaylists(playlists.map{if(it.name==detail.second)it.copy(ids=it.ids-s.id.toString()) else it})
          scope.launch{snackbar.showSnackbar("Dihapus dari daftar putar")}} ) else null),
        openDetail={t,v->openDetail(t,v)},query=query,
        onDeletePlaylist={name->savePlaylists(playlists.filter{it.name!=name});detailStack=detailStack.dropLast(1)},
        onTogglePlaylistSong={name,song->
         savePlaylists(playlists.map{if(it.name==name)it.copy(ids=if(song.id.toString() in it.ids)it.ids-song.id.toString() else it.ids+song.id.toString()) else it})},
        onReorderPlaylist={name,from,to->
         savePlaylists(playlists.map{pl->if(pl.name!=name)pl else{
          val ids=pl.ids.toMutableList()
          if(from in ids.indices&&to in ids.indices)ids.add(to,ids.removeAt(from))
          pl.copy(ids=ids)}})},
        onRestore={id->saveHidden(hidden-id)},
        onRestoreAll={saveHidden(emptySet())})
      cat=="aurora"->Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.TopCenter){
       val engineState=rememberLazyListState()
       LazyColumn(state=engineState,modifier=Modifier.widthIn(max=520.dp).fillMaxWidth()
         .padding(horizontal=Edge).yumaFadingEdge(scrolled=rememberListScrolled(engineState)),
        contentPadding=PaddingValues(top=8.dp,bottom=124.dp)){
        item{Aurora(ctx,prefs,settings,onSettings,player,accent,current,queue,currentIndex)}}}
      cat=="settings"->SettingsScreen(ctx,prefs,settings,onSettings,player,accent,current,queue,currentIndex,actions,
        sleepEnd,sleepEndOfTrack,settingsSection,{settingsSection=it},
        onImported={dataTick++})
      cat=="scan"->ScanScreen(ctx,prefs,songs,granted,onRequestPerm,settings,onSettings,actions,
        onChanged={dataTick++})
      cat=="albums"->AlbumGrid(sorted,accent,settings,actions,songActions(),
       {songsToAdd=it}){openDetail("album",it)}
      cat=="artists"->ArtistList(sorted,accent,settings){openDetail("artist",it)}
      cat=="folders"->FolderList(sorted,accent,settings,actions,
        openFolder={openDetail("folder",it)},openStorage={openDetail("storage",it)})
      cat=="playlists"->PlaylistScreen(playlists,sorted,settings,accent,
        open={openDetail("playlist",it)},onScan={cat="scan"},
        onCreate={showCreatePlaylist=true},
        onImport={importLauncher.launch(arrayOf("text/plain","audio/x-mpegurl","*/*"))})
      else->{
       if(!granted)Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        Text("Izin akses audio belum diberikan.");Spacer(Modifier.height(12.dp))
        Button(onClick=onRequestPerm){Text("Izinkan Akses Audio")}}
       else if(sorted.isEmpty())Box(Modifier.fillMaxSize().padding(24.dp),contentAlignment=Alignment.Center){
        Column(Modifier.clip(RoundedCornerShape(24.dp))
         .glassBg(RoundedCornerShape(24.dp),useHaze=false)
         .padding(horizontal=24.dp,vertical=48.dp),
         horizontalAlignment=Alignment.CenterHorizontally){
         Box(Modifier.size(56.dp).clip(CircleShape)
          .glassBg(CircleShape,useHaze=false,subtle=true)
          .padding(12.dp),contentAlignment=Alignment.Center){
          Icon(Icons.Outlined.MusicNote,null,tint=MaterialTheme.colorScheme.onSurfaceVariant,
           modifier=Modifier.size(28.dp))}
         Spacer(Modifier.height(16.dp))
         Text(if(query.isNotBlank())"Tidak ada yang cocok dengan pencarian." else "Tidak ada lagu.",
          color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.75f),
          textAlign=androidx.compose.ui.text.style.TextAlign.Center)}}
       else SongList(sorted,current,playing,accent,settings,onSettings,actions,songActions())
      }
     }
    }
   }
   if(drawerOpen){
    var drag by remember{mutableFloatStateOf(0f)}
    Box(Modifier.offset(x=drawerW).width(screenW).fillMaxHeight().pointerInput(Unit){
     detectHorizontalDragGestures(
      onDragEnd={val open=drag>=-40f;drag=0f
       if(open)scope.launch{drawerAnim.animateTo(drawerW,tween(280,easing=FastOutSlowInEasing))}
       else drawerOpen=false},
      onDragCancel={drag=0f;scope.launch{drawerAnim.animateTo(drawerW,tween(280,easing=FastOutSlowInEasing))}}){change,d->
      change.consume();drag+=d
      scope.launch{drawerAnim.snapTo((drawerW+with(density){drag.toDp()}).coerceIn(0.dp,drawerW))}}}
     .noRippleClick{drawerOpen=false})}
   else Box(Modifier.align(Alignment.CenterStart).width(28.dp).fillMaxHeight().pointerInput(Unit){
    var drag=0f
    detectHorizontalDragGestures(
     onDragEnd={val open=drag>40f;drag=0f
      if(open)drawerOpen=true
      else scope.launch{drawerAnim.animateTo(0.dp,tween(280,easing=FastOutSlowInEasing))}},
     onDragCancel={drag=0f;scope.launch{drawerAnim.animateTo(0.dp,tween(280,easing=FastOutSlowInEasing))}}){change,d->
     change.consume();drag+=d
     scope.launch{drawerAnim.snapTo(with(density){drag.toDp()}.coerceIn(0.dp,drawerW))}}})
  }
  // sheetProgState dideklarasikan di awal MainScreen
  // Mini player di luar konten bergeser: stay saat drawer dibuka/ditutup,
  // dan tetap di atas navigasi bawah pil.
  if(current!=null&&(!showPlayer||sheetProgState.floatValue>0.25f))Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
   .graphicsLayer{
    val p=if(showPlayer)((sheetProgState.floatValue-0.25f)/0.5f).coerceIn(0f,1f) else 1f
    alpha=p;translationY=(1f-p)*60f}
   .windowInsetsPadding(WindowInsets.safeDrawing)){
    MiniPlayer(current,playing,pos,dur,accent,settings,actions,
     onOpen={showPlayer=true})}
  SnackbarHost(snackbar,Modifier.align(Alignment.BottomCenter)
   .windowInsetsPadding(WindowInsets.safeDrawing)
   .padding(start=14.dp,end=14.dp,bottom=if(current!=null&&!drawerOpen)100.dp else 24.dp)){data->
   Snackbar(data,modifier=Modifier.glassBg(ShapePill,useHaze=false,solid=true),
    containerColor=Color.Transparent,contentColor=MaterialTheme.colorScheme.onSurface,actionColor=accent,shape=ShapePill)}
 }
 }
 if(showSort)FloatSheet("",{showSort=false},compact=true,showClose=false){
  Column(Modifier.fillMaxWidth()){
   Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
    .glassBg(RoundedCornerShape(24.dp),useHaze=false,subtle=true)
    .padding(8.dp),
    verticalArrangement=Arrangement.spacedBy(8.dp)){
    sortOptions.chunked(3).forEach{row->
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
      row.forEach{(id,label)->
       Box(Modifier.weight(1f).height(40.dp)
        .clip(ShapePill)
        .then(if(settings.sort==id)Modifier.background(accent) else Modifier.glassBg(ShapePill,useHaze=false,subtle=true))
        .border(0.5.dp,if(settings.sort==id)accent.copy(alpha=.55f) else Color.Transparent,ShapePill)
        .noRippleClick{onSettings(settings.copy(sort=id))}
        .padding(horizontal=6.dp),contentAlignment=Alignment.Center){
        Text(label,style=MaterialTheme.typography.bodyMedium,lineHeight=16.sp,
         fontWeight=if(settings.sort==id)FontWeight.ExtraBold else FontWeight.SemiBold,
         color=if(settings.sort==id)Color(0xFF171310) else MaterialTheme.colorScheme.onSurface,
         maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,
         textAlign=androidx.compose.ui.text.style.TextAlign.Center)}}}}}
   Text("DAFTAR LAGU",Modifier.padding(top=14.dp,bottom=4.dp),style=MaterialTheme.typography.bodySmall,
    fontWeight=FontWeight.Bold,letterSpacing=1.1.sp,
    color=MaterialTheme.colorScheme.onSurfaceVariant)
   Column(Modifier.fillMaxWidth()){
    listOf(Triple("Cover",settings.showCover){v:Boolean->onSettings(settings.copy(showCover=v))},
     Triple("Nama Berkas",settings.showFileName){v:Boolean->onSettings(settings.copy(showFileName=v))},
     Triple("Ikon '+'",settings.showNext){v:Boolean->onSettings(settings.copy(showNext=v))})
     .forEach{(label,value,onChange)->
      Row(Modifier.fillMaxWidth().heightIn(min=48.dp),
       verticalAlignment=Alignment.CenterVertically){
       Text(label,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge,
        fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
       Spacer(Modifier.width(12.dp))
       SimSwitch(value,onChange)}}}}}
 if(showCreatePlaylist){
  var name by remember{mutableStateOf("")}
  FloatSheet("Buat Daftar Putar Baru",{showCreatePlaylist=false}){
   SimTextField(name,{name=it},Modifier.fillMaxWidth(),label={Text("Nama daftar putar")},singleLine=true)
   Spacer(Modifier.height(14.dp))
   Button(onClick={var nm=name.trim();if(nm.isNotBlank()){
     var n=2;val base=nm;while(playlists.any{it.name==nm}){nm="$base $n";n++}
     savePlaylists(playlists+Playlist(nm,emptyList()));showCreatePlaylist=false;openDetail("playlist",nm)}},
    enabled=name.isNotBlank(),modifier=Modifier.fillMaxWidth().height(48.dp),
    shape=ShapePill){Text("Buat",fontWeight=FontWeight.Bold)}}}
 // Tab terakhir sheet pemutar diingat di sini, di luar key(tick), supaya
 // tab tidak balik ke sampul tiap sheet dibuka lagi.
 val playerPageState=remember{mutableIntStateOf(1)}
 AnimatedVisibility(visible=showPlayer&&current!=null,
  enter=slideInVertically(tween(380)){it}+fadeIn(tween(220)),
  exit=slideOutVertically(tween(340)){it}+fadeOut(tween(200))){
  current?.let{cur->key(PlayerOpenRequest.tick){FullPlayer(cur,playing,pos,dur,accent,settings,onSettings,actions,prefs,
   sleepEnd,sleepEndOfTrack,songActions(),songs,queue,currentIndex,
   onClose={showPlayer=false},onQueue={showQueue=true},pageState=playerPageState,sheetProgState=sheetProgState)}}}
 if(showQueue){
  // Antrean persis simulasi: panel bawah ngambang, judul kiri,
  // jumlah + chevron kanan, titik tiga tiap lagu (bukan X).
  Dialog(onDismissRequest={showQueue=false},properties=DialogProperties(
   usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
  rememberNoDimWindow()
  var qOff by remember{mutableFloatStateOf(900f)}
  val qScope=rememberCoroutineScope()
  var qJob by remember{mutableStateOf<Job?>(null)}
  LaunchedEffect(Unit){Animatable(qOff).animateTo(0f,
   spring(dampingRatio=0.92f,stiffness=340f)){qOff=value}}
  fun qDismiss(){qJob?.cancel();qJob=qScope.launch{
   Animatable(qOff).animateTo(900f,spring(dampingRatio=0.92f,stiffness=340f)){qOff=value}
   showQueue=false}}
  val qDrag=Modifier.pointerInput(Unit){detectVerticalDragGestures(
   onDragStart={qJob?.cancel()},
   onDragEnd={if(qOff>140f)qDismiss() else {qJob?.cancel()
    qJob=qScope.launch{Animatable(qOff).animateTo(0f,
     spring(dampingRatio=0.92f,stiffness=340f)){qOff=value}}}},
   onDragCancel={qJob?.cancel();qJob=qScope.launch{
    Animatable(qOff).animateTo(0f,spring(dampingRatio=0.92f,stiffness=340f)){qOff=value}}})
   {change,d->change.consume();qOff=(qOff+d).coerceAtLeast(0f)}}
  // Tanpa scrim: yang gelap cuma panelnya, seukuran panel.
  Box(Modifier.fillMaxSize().noRippleClick{qDismiss()}){
   Column(Modifier.align(Alignment.BottomCenter)
    .offset{IntOffset(0,qOff.roundToInt())}
    .navigationBarsPadding()
    .padding(start=PanelMargin,end=PanelMargin,bottom=PanelMargin)
    .widthIn(max=PanelMaxW).fillMaxWidth().heightIn(max=PanelMaxH.dp)
    .shadow(12.dp,ShapePanel)
    .clip(ShapePanel)
    .panelBg(ShapePanel)
    .noRippleClick(enabled=false){}
    .padding(horizontal=PanelPad)){
    Box(Modifier.align(Alignment.CenterHorizontally).then(qDrag).padding(top=16.dp,bottom=10.dp)
     .width(PanelHandleW).height(PanelHandleH).clip(ShapePill)
     .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f)))
    Row(Modifier.fillMaxWidth().then(qDrag).padding(bottom=10.dp),
     verticalAlignment=Alignment.CenterVertically){
     Text("Antrean putar",fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleLarge,
      modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
     Spacer(Modifier.width(12.dp))
     Text("${queue.size} lagu",style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.SemiBold,
      color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
     }
    if(queue.isEmpty())Text("Antrean kosong",Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=24.dp),
     color=MaterialTheme.colorScheme.onSurfaceVariant)
    val qReorder=rememberReorderableLazyListState(queueState){from,to->
     val fi=queueIndexOfKey(queue,from.key);val ti=queueIndexOfKey(queue,to.key)
     if(fi>=0&&ti>=0&&fi!=ti)actions.queueMove(fi,ti)}
    LazyColumn(state=queueState,modifier=Modifier.weight(1f,fill=false).fillMaxWidth(),
     contentPadding=PaddingValues(top=4.dp,bottom=4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
     itemsIndexed(queue,key={i,song->queueKey(queue,i)}){i,song->
      var qMenu by remember(song.id){mutableStateOf(false)}
      var qEdit by remember(song.id){mutableStateOf(false)}
      ReorderableItem(qReorder,key=queueKey(queue,i)){_ ->
      val h=LocalYumaHaptics.current
      Box{
      Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
       .background(if(i==currentIndex)accent.copy(alpha=.16f) else Color.Transparent)
       .border(0.5.dp,if(i==currentIndex)accent.copy(alpha=.35f) else Color.Transparent,RoundedCornerShape(12.dp))
       .noRippleClick(onLongClick={qMenu=true}){if(i==currentIndex)actions.toggle() else actions.queuePlay(i)}
       .heightIn(min=64.dp).padding(horizontal=8.dp,vertical=8.dp),
       verticalAlignment=Alignment.CenterVertically){
       CoverSize(song,48.dp,12.dp,true);Spacer(Modifier.width(12.dp))
       Column(Modifier.weight(1f)){
        Text(song.title,color=if(i==currentIndex)accent else MaterialTheme.colorScheme.onSurface,
         fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleSmall,lineHeight=18.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text("${song.artist} · ${song.album}",style=MaterialTheme.typography.bodySmall,lineHeight=17.5.sp,
         color=MaterialTheme.colorScheme.onSurfaceVariant)}
       Column(horizontalAlignment=Alignment.End){
        Text(fmt(song.duration),style=MaterialTheme.typography.labelMedium,
         color=MaterialTheme.colorScheme.onSurfaceVariant)}
       DragHandleCell(Modifier.draggableHandle(
        onDragStarted={h.longPress()},onDragStopped={h.segmentTick()}))}
      if(qMenu)SongMenuSheet(song,songActions{actions.queueRemove(i)},settings,
       {onSettings(it)},{},removeLabel="Hapus dari Antrean",
       onEditTag={qMenu=false;qEdit=true},onClose={qMenu=false})
      if(qEdit)EditMetadataSheet(song){qEdit=false}
      }}}}
    Spacer(Modifier.height(8.dp))}}}}
 songsToAdd?.let{songs->
  val head=songs.firstOrNull()
  var newName by remember(head?.id){mutableStateOf("")}
  FloatSheet("Tambahkan ke Daftar Putar",{songsToAdd=null}){
   Row(verticalAlignment=Alignment.CenterVertically){
    if(head!=null)CoverSize(head,46.dp,10.dp,true)
    Spacer(Modifier.width(12.dp))
    Column{Text(if(songs.size==1)head?.title?:"Lagu" else "$songs.size lagu",
      fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text(if(songs.size==1)head?.artist?:"Album" else
       songs.map{it.album}.distinct().joinToString(),
      style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines=1,overflow=TextOverflow.Ellipsis)}}
   Spacer(Modifier.height(10.dp))
   val ids=songs.map{it.id.toString()}
   playlists.forEach{pl->
    val inside=ids.all{it in pl.ids}
    RadioRow(pl.name,inside,"${pl.ids.size} lagu"){
     savePlaylists(playlists.map{if(it.name==pl.name)it.copy(
       ids=if(inside)it.ids-ids.toSet() else (it.ids+ids).distinct()) else it})
     scope.launch{snackbar.showSnackbar(if(inside)"Dihapus dari ${pl.name}" else "Ditambah ke ${pl.name}")}
     songsToAdd=null}}
   Spacer(Modifier.height(10.dp))
   SimTextField(newName,{newName=it},Modifier.fillMaxWidth(),
    label={Text("Daftar putar baru")},singleLine=true)
   Spacer(Modifier.height(10.dp))
   Button(onClick={var n=newName.trim();if(n.isNotBlank()){
     var k=2;val base=n;while(playlists.any{it.name==n}){n="$base $k";k++}
     savePlaylists(playlists+Playlist(n,ids.distinct()));songsToAdd=null
     scope.launch{snackbar.showSnackbar("Dibuat & ditambah ke $n")}}},
    enabled=newName.isNotBlank(),modifier=Modifier.fillMaxWidth().height(48.dp),
    shape=ShapePill){Text("Buat",fontWeight=FontWeight.Bold)}}}
 songInfo?.let{song->SongInfoDialog(song){songInfo=null}}
 songDelete?.let{song->
  FloatSheet("Hapus Selamanya",{songDelete=null}){
   Text("\"${song.title}\" akan dihapus permanen dari penyimpanan.")
   Text(song.path,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
   Spacer(Modifier.height(16.dp))
   Button(onClick={haptics.confirm();songDelete=null;doDelete(listOf(song))},
    modifier=Modifier.fillMaxWidth().height(48.dp),shape=ShapePill,
    colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFE5534B))){Text("Hapus",fontWeight=FontWeight.Bold)}
   Spacer(Modifier.height(8.dp))
   OutlinedButton(onClick={songDelete=null},modifier=Modifier.fillMaxWidth().height(48.dp),
    shape=ShapePill){Text("Batal")}}}
}
@Composable fun SongInfoDialog(song:Song,onClose:()->Unit){
 val ctx=LocalContext.current
 var extra by remember(song.id){mutableStateOf<List<Pair<String,String>>>(emptyList())}
 LaunchedEffect(song.id){withContext(Dispatchers.IO){
  val rows=mutableListOf<Pair<String,String>>()
  try{val r=MediaMetadataRetriever();r.setDataSource(song.path)
   r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.let{rows+="Bitrate" to "${(it.toLongOrNull()?:0)/1000} kbps"}
   if(Build.VERSION.SDK_INT>=31){
    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.let{
     val hz=it.toIntOrNull()?:0;if(hz>0)rows+="Sample rate" to "${hz/1000f} kHz"}
    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.let{
     val b=it.toIntOrNull()?:0;if(b>0)rows+="Bit depth" to "$b-bit"}}
   r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let{rows+="MIME" to it}
   r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)?.let{if(it.isNotBlank())rows+="Komposer" to it}
   r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)?.let{if(it.isNotBlank())rows+="Tanggal tag" to it}
   r.embeddedPicture?.let{pic->
    val o=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
    android.graphics.BitmapFactory.decodeByteArray(pic,0,pic.size,o)
    if(o.outWidth>0)rows+="Cover" to "${o.outWidth}×${o.outHeight} · ${fmtSize(pic.size.toLong())}"}
   r.release()}catch(e:Exception){}
  try{val ex=android.media.MediaExtractor();ex.setDataSource(song.path)
   for(i in 0 until ex.trackCount){val f=ex.getTrackFormat(i)
    if(f.getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio")==true){
     if(f.containsKey(android.media.MediaFormat.KEY_CHANNEL_COUNT))
      rows+="Kanal" to when(val c=f.getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT)){
       1->"Mono";2->"Stereo";else->"$c kanal"}
     break}}
   ex.release()}catch(e:Exception){}
  val sidecar=listOf("lrc","spl","ttml").firstOrNull{ext->
   File(File(song.path).parent,File(song.path).nameWithoutExtension+".$ext").exists()}
  rows+="Sumber lirik" to when{
   sidecar!=null->"Sidecar .${sidecar.uppercase()}"
   !embeddedLyrics(ctx,song).isNullOrBlank()->"Embedded"
   else->LyricsMulti.cached(song)?.source?.takeIf{it.isNotBlank()}?:"Tidak ada"}
  withContext(Dispatchers.Main){extra=rows}
 }}
 FloatSheet("Info Lagu",onClose){
  Column{
   listOf("Judul" to song.title,"Artis" to song.artist,"Album" to song.album,
    "Tahun" to if(song.year>0)song.year.toString() else "-","Durasi" to fmt(song.duration),
    "Format" to "${extOf(song).uppercase()} · ${qualityOf(song)} · ±${bitrateKbps(song)} kbps",
    "Ukuran" to fmtSize(song.size),"Jumlah Putar" to "${song.plays}×",
    "Berkas" to File(song.path).name,"Folder" to (File(song.path).parent?:"-"),
    "Ditambah" to if(song.dateAdded>0)java.text.SimpleDateFormat("dd MMM yyyy",java.util.Locale("id")).format(java.util.Date(song.dateAdded*1000)) else "-",
    "Diubah" to if(song.dateModified>0)java.text.SimpleDateFormat("dd MMM yyyy",java.util.Locale("id")).format(java.util.Date(song.dateModified*1000)) else "-"
   ).plus(extra).forEach{(k,v)->Row(Modifier.fillMaxWidth().padding(bottom=3.dp)
     .clip(RoundedCornerShape(18.dp))
     .glassBg(RoundedCornerShape(18.dp),useHaze=false,subtle=true)
     .padding(horizontal=18.dp,vertical=12.dp),
     verticalAlignment=Alignment.CenterVertically){
     Text(k,Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurfaceVariant,
      style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Medium)
     Text(v,Modifier.weight(1.4f),style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold,
      textAlign=androidx.compose.ui.text.style.TextAlign.End)}}}}
}


// ---------- Edit Metadata: tulis beneran ke file MP3/FLAC/M4A ----------
data class MetaCandidate(val title:String,val artist:String,val album:String,
 val year:String,val track:String,val coverUrl:String)
fun httpBytes(url:String):ByteArray{
 val c=java.net.URL(url).openConnection() as java.net.HttpURLConnection
 c.connectTimeout=12000;c.readTimeout=20000
 c.setRequestProperty("User-Agent","Mplayer/0.2.72")
 try{return c.inputStream.use{it.readBytes()}}finally{c.disconnect()}}
fun httpText(url:String):String=httpBytes(url).toString(Charsets.UTF_8)
fun searchMetaInternet(title:String,artist:String):List<MetaCandidate>{
 val q=java.net.URLEncoder.encode("$artist $title","UTF-8")
 val root=JSONObject(httpText("https://itunes.apple.com/search?term=$q&media=music&entity=song&limit=12"))
 val arr=root.optJSONArray("results")?:return emptyList()
 val out=mutableListOf<MetaCandidate>()
 for(i in 0 until arr.length()){val o=arr.optJSONObject(i)?:continue
  if(o.optString("kind")!="song")continue
  out+=MetaCandidate(o.optString("trackName"),o.optString("artistName"),
   o.optString("collectionName"),o.optString("releaseDate").take(4),
   if(o.optInt("trackNumber")>0)o.optInt("trackNumber").toString() else "",
   o.optString("artworkUrl100").replace("100x100bb","600x600bb"))}
 return out}
fun searchLyricsInternet(title:String,artist:String):String?{
 val t=java.net.URLEncoder.encode(title,"UTF-8")
 val a=java.net.URLEncoder.encode(artist,"UTF-8")
 val arr=JSONArray(httpText("https://lrclib.net/api/search?track_name=$t&artist_name=$a"))
 var plain:String?=null
 for(i in 0 until arr.length()){val o=arr.optJSONObject(i)?:continue
  val synced=o.optString("syncedLyrics")
  if(synced.isNotBlank())return synced
  if(plain==null&&o.optString("plainLyrics").isNotBlank())plain=o.optString("plainLyrics")}
 return plain}
// Tulis metadata+lirik+cover ke file asli lewat file sementara:
// verifikasi baca-balik dulu, backup sebelum ganti, gagal = asli utuh.
fun writeMetadataToFile(ctx:Context,song:Song,title:String,artist:String,album:String,
 year:String,track:String?,lyrics:String?,cover:ByteArray?):String{
 val ext=extOf(song)
 if(ext !in setOf("mp3","flac","m4a")){
  // MP3/FLAC/M4A tetap di jaudiotagger di bawah. Format lain dilayani
  // TagLib lalu lofty lewat TagEngine, dengan disiplin yang sama: salinan
  // sementara, tulis, verifikasi baca-balik, backup, ganti atomik.
  val used=TagEngine.writeFile(ctx,song,
   TagEngine.Patch(title=title,artist=artist,album=album,year=year,track=track,
    lyrics=lyrics?.let{normalizeEditedLyrics(it)}),cover)
  return "Tersimpan ke file .$ext lewat ${used.label}. " +
   "Backup sebelum edit ada di folder backup-metadata."
 }
 val src=File(song.path)
 if(!src.isFile)throw IllegalStateException("File lagu tidak ditemukan di ${song.path}")
 // Salinan kerja di folder yang sama bila bisa, biar ganti file atomik (rename).
 var tmp=if(src.parentFile?.canWrite()==true)
  File(src.parentFile,".mplayer-edit-${song.id}.$ext")
  else File(ctx.cacheDir,"editmeta-${song.id}.$ext")
 try{
  try{src.inputStream().use{input->tmp.outputStream().use{input.copyTo(it)}}}
  catch(e:Exception){
   if(tmp.parentFile==ctx.cacheDir)throw e
   runCatching{tmp.delete()}
   tmp=File(ctx.cacheDir,"editmeta-${song.id}.$ext")
   src.inputStream().use{input->tmp.outputStream().use{input.copyTo(it)}}}
  val af=if(ext=="m4a")null else org.jaudiotagger.audio.AudioFileIO.read(tmp)
  val tag:org.jaudiotagger.tag.Tag=if(ext=="m4a")
   try{org.jaudiotagger.audio.mp4.Mp4TagReader().read(tmp.toPath())}
   catch(e:Exception){throw IllegalStateException(
    "Tag M4A gagal dibaca, file asli tidak disentuh.")}
  else af!!.tagOrCreateAndSetDefault
  // null = field tidak disentuh pengguna, biarkan isi aslinya.
  fun set(key:org.jaudiotagger.tag.FieldKey,v:String?){
   if(v==null)return
   if(v.isBlank())runCatching{tag.deleteField(key)}
   else tag.setField(key,v.trim())}
  set(org.jaudiotagger.tag.FieldKey.TITLE,title)
  set(org.jaudiotagger.tag.FieldKey.ARTIST,artist)
  set(org.jaudiotagger.tag.FieldKey.ALBUM,album)
  set(org.jaudiotagger.tag.FieldKey.YEAR,year)
  set(org.jaudiotagger.tag.FieldKey.TRACK,track)
  set(org.jaudiotagger.tag.FieldKey.LYRICS,lyrics?.let{normalizeEditedLyrics(it)})
  if(cover!=null&&cover.isNotEmpty()){
   val art=org.jaudiotagger.tag.images.ArtworkFactory.getNew()
   art.setBinaryData(cover)
   art.setMimeType(if(cover.size>4&&cover[0]==0x89.toByte())"image/png" else "image/jpeg")
   art.setPictureType(3)
   runCatching{tag.deleteArtworkField()}
   tag.setField(art)}
  if(ext=="m4a")org.jaudiotagger.audio.mp4.Mp4TagWriter("m4a").write(tag,tmp.toPath())
  else af!!.commit()
  // Baca balik file sementara: pastikan benar-benar kesimpan sebelum ganti asli.
  val check:org.jaudiotagger.tag.Tag=if(ext=="m4a")
   org.jaudiotagger.audio.mp4.Mp4TagReader().read(tmp.toPath())
  else org.jaudiotagger.audio.AudioFileIO.read(tmp).tag
   ?:throw IllegalStateException("Verifikasi gagal, file asli tidak disentuh.")
  fun eq(key:org.jaudiotagger.tag.FieldKey,v:String)=
   v.isBlank()||check.getFirst(key).trim()==v.trim()
  if(!eq(org.jaudiotagger.tag.FieldKey.TITLE,title)||
     !eq(org.jaudiotagger.tag.FieldKey.ARTIST,artist)||
     !eq(org.jaudiotagger.tag.FieldKey.ALBUM,album))
   throw IllegalStateException("Verifikasi metadata gagal, file asli tidak disentuh.")
  if(!lyrics.isNullOrBlank()&&check.getFirst(org.jaudiotagger.tag.FieldKey.LYRICS).isBlank())
   throw IllegalStateException("Verifikasi lirik gagal, file asli tidak disentuh.")
  if(cover!=null&&cover.isNotEmpty()&&(check.firstArtwork?.binaryData?.size?:0)==0)
   throw IllegalStateException("Verifikasi cover gagal, file asli tidak disentuh.")
  // Backup asli di folder app, baru ganti.
  val backupDir=File(ctx.getExternalFilesDir(null),"backup-metadata").apply{mkdirs()}
  val backup=File(backupDir,"${src.nameWithoutExtension}-${System.currentTimeMillis()}.$ext")
  src.inputStream().use{input->backup.outputStream().use{input.copyTo(it)}}
  // Backup tidak menumpuk: satu backup terakhir per lagu.
  backupDir.listFiles()?.filter{
   it.name.startsWith(src.nameWithoutExtension+"-")&&it!=backup
  }?.forEach{runCatching{it.delete()}}
  try{
   // Folder sama: rename atomik, asli tidak pernah setengah tertulis.
   if(tmp.parentFile==src.parentFile&&tmp.renameTo(src)){
    // beres atomik
   }else try{tmp.inputStream().use{input->src.outputStream().use{input.copyTo(it)}}}
   catch(e:Exception){
    val out=ctx.contentResolver.openOutputStream(song.uri,"wt")
     ?:throw IllegalStateException("Tidak ada izin tulis. Aktifkan akses semua file.")
    tmp.inputStream().use{input->out.use{input.copyTo(it)}}}
  }catch(e:Exception){
   // Ganti gagal di tengah: pulihkan dari backup.
   runCatching{backup.inputStream().use{input->src.outputStream().use{input.copyTo(it)}}}
   throw e}
  // Override lama dibuang biar metadata asli file yang tampil.
  val prefs=ctx.getSharedPreferences("mplayer",0)
  runCatching{val obj=JSONObject(prefs.getString("tagOverrides","{}"))
   obj.remove(song.id.toString())
   prefs.edit().putString("tagOverrides",obj.toString()).apply()}
  LyricCache.remove(song.id);CoverCache.clear()
  MediaScannerConnection.scanFile(ctx,arrayOf(src.absolutePath),null,null)
  return "Tersimpan ke file .$ext. Backup sebelum edit ada di folder backup-metadata."
 }finally{runCatching{tmp.delete()}}}
@Composable fun EditMetadataSheet(song:Song,onClose:()->Unit){
 val ctx=LocalContext.current
 val scope=rememberCoroutineScope()
 var title by remember(song.id){mutableStateOf(song.title)}
 var artist by remember(song.id){mutableStateOf(song.artist)}
 var album by remember(song.id){mutableStateOf(song.album)}
 var year by remember(song.id){mutableStateOf(if(song.year>0)song.year.toString() else "")}
 var track by remember(song.id){mutableStateOf("")}
 var trackLoaded by remember(song.id){mutableStateOf(false)}
 var trackTouched by remember(song.id){mutableStateOf(false)}
 var lyrics by remember(song.id){mutableStateOf("")}
 var lyricsLoaded by remember(song.id){mutableStateOf(false)}
 var cover by remember(song.id){mutableStateOf<ByteArray?>(null)}
 var candidates by remember(song.id){mutableStateOf<List<MetaCandidate>>(emptyList())}
 var busy by remember(song.id){mutableStateOf(false)}
 var status by remember(song.id){mutableStateOf("")}
 var saved by remember(song.id){mutableStateOf(false)}
 LaunchedEffect(song.id){
  val raw0=withContext(Dispatchers.IO){
   // Format di luar MP3/FLAC/M4A dibaca TagLib/lofty (TagEngine); untuk
   // tiga format itu TagEngine mengembalikan null dan jalur lama tetap.
   embeddedLyrics(ctx,song)?:TagEngine.lyrics(song.path)
    ?:loadLyricDocCached(ctx,song).lines.joinToString("\n"){line->
    if(line.time>=0)"[%02d:%05.2f]%s".format(line.time/60000,(line.time%60000)/1000.0,line.text)
    else line.text}}
  val rawLines=normalizeEditedLyrics(raw0).lines()
  val firstTimedLine=rawLines.indexOfFirst{
   Regex("""\[\d+:\d+""").containsMatchIn(it)}
  val raw=if(firstTimedLine>0)rawLines.drop(firstTimedLine).joinToString("\n")
   else rawLines.joinToString("\n")
  if(lyrics.isBlank())lyrics=raw
  lyricsLoaded=true
  val existingTrack=withContext(Dispatchers.IO){runCatching{
   val f=File(song.path);val ext=extOf(song)
   if(TagEngine.handlesExt(ext))TagEngine.read(song.path)?.track
   else{
    val t=if(ext=="m4a")org.jaudiotagger.audio.mp4.Mp4TagReader().read(f.toPath())
     else org.jaudiotagger.audio.AudioFileIO.read(f).tag
    t?.getFirst(org.jaudiotagger.tag.FieldKey.TRACK)?.trim()}}.getOrNull()}
  if(!trackTouched&&!existingTrack.isNullOrBlank())
   track=existingTrack.filter{c->c.isDigit()}
  trackLoaded=true}
 LaunchedEffect(saved){if(saved){delay(900);onClose()}}
 val pickCover=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
  if(uri!=null)scope.launch{busy=true
   try{cover=withContext(Dispatchers.IO){
    ctx.contentResolver.openInputStream(uri)?.use{it.readBytes()}}
    status=if(cover!=null)"Cover dipilih dari galeri, belum kesimpan. Pencet Simpan buat nulis ke file."
     else "Cover gagal dibaca."}
   catch(e:Exception){status="Cover gagal dibaca: ${e.message}"}
   busy=false}}
 var pendingSave by remember(song.id){mutableStateOf(false)}
 val writeConsent=rememberLauncherForActivityResult(
  ActivityResultContracts.StartIntentSenderForResult()){result->
  if(result.resultCode==Activity.RESULT_OK)pendingSave=true
  else status="Izin tulis file ditolak, file asli tidak disentuh."}
 FloatSheet("",onClose,maxH=760,showClose=false){
  Row(verticalAlignment=Alignment.CenterVertically){
   val bmp=remember(cover){cover?.let{decodeSampled(it,512)?.asImageBitmap()}}
   if(bmp!=null)Image(bmp,null,Modifier.size(84.dp).clip(ShapeControl),
    contentScale=ContentScale.Crop)
   else CoverSize(song,84.dp,14.dp,true)
   Spacer(Modifier.width(14.dp))
   Column(Modifier.weight(1f)){
    Text(File(song.path).name,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.bodyMedium,
     maxLines=2,overflow=TextOverflow.Ellipsis)
    Text("Format .${extOf(song)} · ditulis beneran ke file",
     color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick={pickCover.launch("image/*")},enabled=!busy,shape=ShapePill){
     YumaIcon(R.drawable.yuma_image,MaterialTheme.colorScheme.primary,18.dp)
     Spacer(Modifier.width(8.dp));Text("Ganti Cover")}}}
  Spacer(Modifier.height(12.dp))
  SimTextField(title,{title=it},Modifier.fillMaxWidth(),label={Text("Judul")},singleLine=true)
  Spacer(Modifier.height(10.dp))
  SimTextField(artist,{artist=it},Modifier.fillMaxWidth(),label={Text("Artis")},singleLine=true)
  Spacer(Modifier.height(10.dp))
  SimTextField(album,{album=it},Modifier.fillMaxWidth(),label={Text("Album")},singleLine=true)
  Spacer(Modifier.height(10.dp))
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
   SimTextField(year,{year=it.filter{c->c.isDigit()}},Modifier.weight(1f),
    label={Text("Tahun")},singleLine=true)
   SimTextField(track,{trackTouched=true;track=it.filter{c->c.isDigit()}},Modifier.weight(1f),
    label={Text("Nomor Track")},singleLine=true)}
  Spacer(Modifier.height(10.dp))
  SimTextField(lyrics,{lyrics=it},Modifier.fillMaxWidth(),
   label={Text(if(lyricsLoaded)"Lirik" else "Lirik, lagi dimuat...")},
   minLines=6,maxLines=10)
  Spacer(Modifier.height(12.dp))
  OutlinedButton(onClick={
   busy=true;status="Nyari di internet..."
   scope.launch{try{
     candidates=withContext(Dispatchers.IO){searchMetaInternet(title,artist)}
     status=if(candidates.isEmpty())"Tidak ketemu di internet. Coba perbaiki judul/artisnya, atau isi manual."
      else "Ketemu ${candidates.size} kandidat. Tap yang cocok, periksa dulu, baru Simpan."}
    catch(e:Exception){status="Gagal nyari di internet: ${e.message}"}
    busy=false}},
   enabled=!busy,modifier=Modifier.fillMaxWidth().height(48.dp),
   shape=ShapePill){Text("Cari di Internet",fontWeight=FontWeight.Bold)}
  candidates.forEach{cand->
   Spacer(Modifier.height(8.dp))
   Column(Modifier.fillMaxWidth().clip(ShapeControl)
    .glassBg(ShapeControl,useHaze=false,subtle=true)
    .noRippleClick(enabled=!busy){
     busy=true;status="Mengambil metadata…"
     scope.launch{try{
       title=cand.title;artist=cand.artist;album=cand.album
       if(cand.year.isNotBlank())year=cand.year
       if(cand.track.isNotBlank()){trackTouched=true;track=cand.track}
       if(cand.coverUrl.isNotBlank())
        cover=withContext(Dispatchers.IO){httpBytes(cand.coverUrl)}
       val found=withContext(Dispatchers.IO){
        runCatching{searchLyricsInternet(cand.title,cand.artist)}.getOrNull()}
       if(!found.isNullOrBlank())lyrics=found
       status=if(found.isNullOrBlank())
        "Metadata terisi. Lirik tidak ketemu."
        else "Metadata, cover, sama lirik keisi. Periksa dulu, baru Simpan."
       candidates=emptyList()}
      catch(e:Exception){status="Gagal ngambil kandidat: ${e.message}"}
      busy=false}}
    .padding(horizontal=14.dp,vertical=11.dp)){
    Text("${cand.title} — ${cand.artist}",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.labelLarge,
     maxLines=1,overflow=TextOverflow.Ellipsis)
    Text("${cand.album}${if(cand.year.isNotBlank())" · ${cand.year}" else ""}",
     color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall,
     maxLines=1,overflow=TextOverflow.Ellipsis)}}
  if(status.isNotBlank()){Spacer(Modifier.height(12.dp))
   Text(status,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)}
  Spacer(Modifier.height(14.dp))
  fun doSave(allowConsent:Boolean){
   busy=true;status="Nulis ke file..."
   scope.launch{try{
     status=withContext(Dispatchers.IO){
      writeMetadataToFile(ctx,song,title,artist,album,year,
       if(trackLoaded||trackTouched)track else null,
       if(lyricsLoaded)lyrics else null,cover)}
     saved=true}
    catch(e:Exception){
     val noAccess=e is SecurityException||
      (e.message?.contains("has no access")==true)
     if(noAccess&&allowConsent&&Build.VERSION.SDK_INT>=30){
      status="Setujui izin tulis di dialog."
      busy=false
      try{writeConsent.launch(IntentSenderRequest.Builder(
       MediaStore.createWriteRequest(ctx.contentResolver,listOf(song.uri)).intentSender).build())}
      catch(e2:Exception){status="Izin tulis gagal diminta: ${e2.message}"}
     }else status=if(noAccess)
      "Izin ditolak, file asli aman. Coba Simpan lagi."
      else e.message?:"Gagal nyimpan, file asli tidak disentuh."}
    if(!saved)busy=false}}
  LaunchedEffect(pendingSave){if(pendingSave){pendingSave=false;doSave(false)}}
  Button(onClick={doSave(true)},
   enabled=!busy,modifier=Modifier.fillMaxWidth().height(52.dp),
   shape=ShapePill){
   Text(if(busy)"Sebentar..." else "Simpan ke File",fontWeight=FontWeight.Bold)}
  Spacer(Modifier.height(6.dp))
 }
}

// Menu titik tiga lagu di daftar: urut persis simulasi
// Isi menu lagu. Dibuka long-press baris; titik tiga di ujung baris
// sudah dibuang. Dipakai bersama baris Lagu, detail Album/Artis/Folder/
// Daftar Putar, dan Antrean. editTag dipegang pemanggil supaya state-nya
// tidak hilang saat sheet ditutup.
@Composable fun SongMenuSheet(song:Song,sa:SongActions,settings:Settings,
 onSettings:(Settings)->Unit,onPick:(Song)->Unit,removeLabel:String="Hapus dari Daftar Putar",
 onEditTag:()->Unit,onClose:()->Unit){
 FloatSheet("",onClose,showClose=false){
    val menuCtx=LocalContext.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
     .glassBg(RoundedCornerShape(24.dp),useHaze=false,subtle=true)
     .padding(horizontal=12.dp,vertical=10.dp),
     verticalAlignment=Alignment.CenterVertically){
     CoverSize(song,54.dp,12.dp,true);Spacer(Modifier.width(14.dp))
     Column(Modifier.weight(1f)){
      Text(song.title,fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
      Text("${song.artist} · ${song.album}",style=MaterialTheme.typography.bodyMedium,lineHeight=18.sp,
       color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)}
     IconButton(onClick={
      val cm=menuCtx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
      cm.setPrimaryClip(android.content.ClipData.newPlainText("judul",song.title))}){
      Icon(Icons.Outlined.ContentCopy,null,modifier=Modifier.size(21.dp),
       tint=MaterialTheme.colorScheme.primary)}}
    Spacer(Modifier.height(12.dp))
    MenuRow(R.drawable.yuma_person,"Artis"){onClose();sa.goArtist(song)}
    MenuRow(R.drawable.yuma_album,"Album"){onClose();sa.goAlbum(song)}
    MenuRow(R.drawable.yuma_edit,"Edit Metadata"){onEditTag()}
    MenuRow(Icons.Outlined.Info,"Info Lagu"){onClose();sa.info(song)}
    if(sa.removeFromPlaylist!=null)
     MenuRow(Icons.Outlined.RemoveCircleOutline,removeLabel){
      onClose();sa.removeFromPlaylist.invoke(song)}
    MenuRow(Icons.Outlined.Delete,"Delete"){onClose();sa.delete(song)}
    MenuRow(R.drawable.yuma_check,"Pilih"){onClose();onPick(song)}
 }
}
// Menu titik tiga layar putar: urut persis simulasi + kartu salin
@Composable fun PlayerMenu(song:Song,sa:SongActions,settings:Settings){
 var menu by remember{mutableStateOf(false)}
 var editMeta by remember{mutableStateOf(false)}
 val ctx=LocalContext.current
 Box{
  DotBtn(Color.White,"Opsi lagu"){menu=true}
  if(menu)FloatSheet("",{menu=false},compact=true,showClose=false){
   Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
    .glassBg(RoundedCornerShape(24.dp),useHaze=false,subtle=true)
    .padding(horizontal=12.dp,vertical=10.dp),
    verticalAlignment=Alignment.CenterVertically){
    CoverSize(song,44.dp,10.dp,true);Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)){
     Text(song.title,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text("${song.artist} · ${song.album}",style=MaterialTheme.typography.labelMedium,lineHeight=16.sp,
      color=MaterialTheme.colorScheme.onSurfaceVariant)}
    IconButton(onClick={
     val cm=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
     cm.setPrimaryClip(android.content.ClipData.newPlainText("judul",song.title))}){
     Icon(Icons.Outlined.ContentCopy,null,modifier=Modifier.size(21.dp),tint=MaterialTheme.colorScheme.primary)}}
   Spacer(Modifier.height(12.dp))
   Column(Modifier.fillMaxWidth()){
   MenuRow(R.drawable.yuma_add,"Tambahkan ke Daftar Putar",compact=true){menu=false;sa.addPlaylist(song)}
   MenuRow(R.drawable.yuma_queue_music,"Putar Selanjutnya",compact=true){menu=false;sa.playNext(song)}
   MenuRow(Icons.Outlined.Share,"Bagikan",compact=true){menu=false
    try{val send=Intent(Intent.ACTION_SEND).apply{type="audio/*"
     putExtra(Intent.EXTRA_STREAM,song.uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}
     ctx.startActivity(Intent.createChooser(send,"Bagikan lagu"))}catch(e:Exception){}}
   MenuRow(R.drawable.yuma_person,"Artis: ${song.artist}",compact=true){menu=false;sa.goArtist(song)}
   MenuRow(R.drawable.yuma_album,"Album: ${song.album}",compact=true){menu=false;sa.goAlbum(song)}
   MenuRow(R.drawable.yuma_edit,"Edit Metadata",compact=true){menu=false;editMeta=true}
   MenuRow(Icons.Outlined.Info,"Informasi Lagu",compact=true){menu=false;sa.info(song)}
   MenuRow(Icons.Outlined.VisibilityOff,"Sembunyikan lagu",compact=true){menu=false;sa.hide(song)}
   MenuRow(Icons.Outlined.Delete,"Hapus Selamanya",compact=true){menu=false;sa.delete(song)}
   }
  }
  if(editMeta)EditMetadataSheet(song){editMeta=false}
 }
}
@Composable fun SongRow(song:Song,active:Boolean,playing:Boolean,accent:Color,settings:Settings,
 onSettings:(Settings)->Unit,actions:Actions,sa:SongActions,onClick:()->Unit,
 selectMode:Boolean=false,picked:Boolean=false,onPick:(Song)->Unit={},number:Int?=null,
 trailingX:((Song)->Unit)?=null,dragHandle:(@Composable ()->Unit)?=null){
 // Baris lagu langsung di atas background layar: tanpa kotak, tanpa
 // border, tanpa tint baris aktif. Aktif cuma bikin teks judul beraksen.
 // Menu lagu dibuka long-press, bukan titik tiga.
 var menu by remember(song.id){mutableStateOf(false)}
 var editTag by remember(song.id){mutableStateOf(false)}
 Box{
 Row(Modifier.fillMaxWidth().heightIn(min=64.dp).yumaReveal("song-${song.id}").yumaScrollCurve()
  .noRippleClick(onLongClick={if(!selectMode)menu=true}){onClick()}.padding(horizontal=8.dp,vertical=8.dp),
  verticalAlignment=Alignment.CenterVertically){
  if(selectMode){
   Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp))
    .background(if(picked)accent else Color.Transparent)
    .border(1.5.dp,if(picked)accent else MaterialTheme.colorScheme.outlineVariant,RoundedCornerShape(7.dp)),contentAlignment=Alignment.Center){
    if(picked)YumaIcon(R.drawable.yuma_check,
     if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White,14.dp)}
   Spacer(Modifier.width(12.dp))}
  if(number!=null){Text("$number",Modifier.width(26.dp),fontSize=14.sp,fontWeight=FontWeight.SemiBold,textAlign=androidx.compose.ui.text.style.TextAlign.Center,
    color=MaterialTheme.colorScheme.onSurfaceVariant);Spacer(Modifier.width(4.dp))}
  if(settings.showCover){CoverSize(song,48.dp,12.dp,true);Spacer(Modifier.width(12.dp))}
  Column(Modifier.weight(1f)){
   Text(if(settings.showFileName)File(song.path).name else song.title,
    color=if(active)accent else MaterialTheme.colorScheme.onSurface.copy(alpha=.85f),
    fontWeight=FontWeight.Bold,fontSize=14.5.sp,lineHeight=18.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
   Text(if(settings.showFileName)"${song.title} · ${song.artist}" else "${song.artist} · ${song.album}",
    fontSize=12.5.sp,lineHeight=17.5.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines=1,overflow=TextOverflow.Ellipsis)}
  Spacer(Modifier.width(8.dp))
  Column(horizontalAlignment=Alignment.End){
   Text(fmt(song.duration),color=MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize=12.5.sp,fontWeight=FontWeight.SemiBold)}
  Spacer(Modifier.width(4.dp))
  if(settings.showNext&&!selectMode)
   PillIconBtn(R.drawable.yuma_add,accent,label="Putar selanjutnya"){sa.playNext(song)}
  if(trailingX!=null)
   PillIconBtn(R.drawable.yuma_close,label="Hapus dari daftar"){trailingX(song)}
  dragHandle?.invoke()}
 if(menu)SongMenuSheet(song,sa,settings,onSettings,onPick,
  onEditTag={menu=false;editTag=true},onClose={menu=false})
 if(editTag)EditMetadataSheet(song){editTag=false}
 }
}
@Composable fun SongList(list:List<Song>,current:Song?,playing:Boolean,accent:Color,settings:Settings,
 onSettings:(Settings)->Unit,actions:Actions,sa:SongActions){
 var selectMode by remember{mutableStateOf(false)}
 var selected by remember{mutableStateOf<Set<Long>>(emptySet())}
 BackHandler(enabled=selectMode){selectMode=false;selected=emptySet()}
 val listState=rememberLazyListState()
 Box{
  LazyColumn(state=listState,modifier=Modifier.padding(horizontal=Edge)
   .yumaFadingEdge(scrolled=rememberListScrolled(listState)),
   contentPadding=PaddingValues(top=8.dp,bottom=124.dp),
   verticalArrangement=Arrangement.spacedBy(8.dp)){
   itemsIndexed(list,key={i,song->"$i-${song.id}"}){i,song->
    SongRow(song,song.id==current?.id,playing,accent,settings,onSettings,actions,sa,
     onClick={if(selectMode)selected=if(song.id in selected)selected-song.id else selected+song.id
      else actions.play(list,i)},
     selectMode=selectMode,picked=song.id in selected,
     onPick={selectMode=true;selected=setOf(it.id)})}}
  if(selectMode)Box(Modifier.align(Alignment.BottomCenter).padding(bottom=100.dp)){
   val picks=list.filter{it.id in selected}
   BulkBar(selected.size,list.isNotEmpty()&&selected.size==list.size,accent,
    onClose={selectMode=false;selected=emptySet()},
    onAll={selected=if(selected.size==list.size)emptySet() else list.map{it.id}.toSet()},
    onPlay={if(picks.isNotEmpty()){actions.play(picks,0);selectMode=false;selected=emptySet()}},
    onNext={if(current==null)actions.play(picks,0) else picks.asReversed().forEach{actions.playNext(it)};selectMode=false;selected=emptySet()},
    onDelete={sa.bulkDelete(picks);selectMode=false;selected=emptySet()})}
 }
}
@Composable fun AlbumGrid(sorted:List<Song>,accent:Color,settings:Settings,actions:Actions,
 sa:SongActions,onAddAlbum:(List<Song>)->Unit,open:(String)->Unit){
 // Urut album dibuang (keputusan Bos): selalu urut judul.
 val albums=remember(sorted){sorted.groupBy{it.album}.entries.sortedBy{it.key.lowercase()}}
 val state=rememberLazyGridState();val scope=rememberCoroutineScope()
 val showRail=true
 Box{
  LazyVerticalGrid(GridCells.Fixed(settings.gridCols),state=state,
   modifier=Modifier.yumaFadingEdge(scrolled=rememberGridScrolled(state)),
   contentPadding=PaddingValues(start=Edge,end=if(showRail)40.dp else Edge,top=8.dp,bottom=124.dp),
   horizontalArrangement=Arrangement.spacedBy(8.dp),
   verticalArrangement=Arrangement.spacedBy(8.dp)){
   items(albums,key={it.key}){(name,list)->AlbumCard(name,list,settings,
    onPlay={actions.play(list,0)},
    onPlayNext={list.asReversed().forEach{actions.playNext(it)}},
    onAddToPlaylist={onAddAlbum(list)},
    onDelete={sa.bulkDelete(list)},
    onClick={open(name)})}
  }
  if(showRail)Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end=3.dp,top=8.dp,bottom=182.dp)){
   AlphaRail(('A'..'Z').map{it.toString()}+listOf("#"),
    albums.map{letterOf(it.key)}.toSet()){letter->
    val idx=albums.indexOfFirst{letterOf(it.key)==letter}
    if(idx>=0)scope.launch{state.animateScrollToItem(idx)}}}}
}
// Panel menu album: sampul + judul + artis, jumlah lagu dan total
// durasi, lalu Putar, Putar Berikutnya, + Daftar Putar, Hapus. Panel
// glass seukuran isi, tanpa scrim selayar; ketuk luar menutup.
@Composable fun AlbumMenuSheet(name:String,list:List<Song>,settings:Settings,
 onPlay:()->Unit,onPlayNext:()->Unit,onAddToPlaylist:()->Unit,onDelete:()->Unit,onClose:()->Unit){
 FloatSheet("",onClose,showClose=false){
  Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
   .glassBg(RoundedCornerShape(24.dp),useHaze=false,subtle=true)
   .padding(horizontal=12.dp,vertical=10.dp),
   verticalAlignment=Alignment.CenterVertically){
   if(list.isNotEmpty())CoverSize(list.first(),54.dp,12.dp,true)
   Spacer(Modifier.width(14.dp))
   Column(Modifier.weight(1f)){
    Text(name,fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleMedium,
     maxLines=1,overflow=TextOverflow.Ellipsis)
    Text(list.firstOrNull()?.artist?:"Artis Tidak Diketahui",
     style=MaterialTheme.typography.bodyMedium,lineHeight=18.sp,
     color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
    Text("${list.size} lagu · ${fmtLong(list.sumOf{it.duration})}",
     style=MaterialTheme.typography.labelMedium,
     color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)}}
  Spacer(Modifier.height(12.dp))
  MenuRow(Icons.Outlined.PlayArrow,"Putar"){onClose();onPlay()}
  MenuRow(R.drawable.yuma_queue_music,"Putar Berikutnya"){onClose();onPlayNext()}
  MenuRow(R.drawable.yuma_add,"+ Daftar Putar"){onClose();onAddToPlaylist()}
  MenuRow(Icons.Outlined.Delete,"Hapus"){onClose();onDelete()}
 }
}
@Composable fun AlbumCard(name:String,list:List<Song>,settings:Settings,onPlay:()->Unit,
 onPlayNext:()->Unit={},onAddToPlaylist:()->Unit={},onDelete:()->Unit={},onClick:()->Unit){
 var menu by remember(name){mutableStateOf(false)}
 Box{
 Column(Modifier.yumaReveal("album-$name").yumaScrollCurve()
  .clip(RoundedCornerShape(20.dp))
  .glassBg(RoundedCornerShape(20.dp),useHaze=false,subtle=true)
  .padding(horizontal=8.dp,vertical=8.dp).noRippleClick(onLongClick={menu=true}){onClick()}){
  Box{
   Cover(list.first(),Modifier.fillMaxWidth().aspectRatio(1f)
    .shadow(6.dp,RoundedCornerShape(when(settings.gridCols){2->24.dp;3->20.dp;else->16.dp}))
    .border(0.5.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=.22f),
     RoundedCornerShape(when(settings.gridCols){2->24.dp;3->20.dp;else->16.dp})),
    when(settings.gridCols){2->24.dp;3->20.dp;else->16.dp},true,512)
   Box(Modifier.align(Alignment.BottomEnd).padding(10.dp)
    .size(when(settings.gridCols){2->44.dp;3->36.dp;else->30.dp})
    .shadow(4.dp,CircleShape).clip(CircleShape)
    .background(MaterialTheme.colorScheme.primary)
    .noRippleClick(label="Putar album"){onPlay()},
    contentAlignment=Alignment.Center){
    Icon(Icons.Outlined.PlayArrow,null,
     tint=if(MaterialTheme.colorScheme.primary.luminance()>0.45f)Color(0xFF171310) else Color.White,
     modifier=Modifier.size(when(settings.gridCols){2->22.dp;3->18.dp;else->15.dp}))}}
  // Metadata (jumlah lagu, tahun, artis) dibuang: tinggal sampul + judul.
  Spacer(Modifier.height(4.dp))
  Text(name,fontWeight=FontWeight.Bold,
   fontSize=when(settings.gridCols){2->14.5.sp;3->13.sp;else->11.5.sp},
   lineHeight=when(settings.gridCols){2->19.sp;3->17.sp;else->15.sp},
   maxLines=if(settings.gridCols==2)1 else 2,overflow=TextOverflow.Ellipsis,
   modifier=if(settings.gridCols==2)Modifier else Modifier.heightIn(min=30.dp))}
 if(menu)AlbumMenuSheet(name,list,settings,onPlay,onPlayNext,onAddToPlaylist,onDelete){menu=false}
 }
}
@Composable fun ArtistList(sorted:List<Song>,accent:Color,settings:Settings,open:(String)->Unit){
 val artists=remember(sorted,settings.artistSort){sorted.groupBy{it.artist}.entries.let{list->
  val unknown=list.filter{it.key=="Artis Tidak Diketahui"}
  val rest=list.filter{it.key!="Artis Tidak Diketahui"}.let{r->when(settings.artistSort){
   "count"->r.sortedWith(compareByDescending<Map.Entry<String,List<Song>>>{it.value.size}.thenBy{it.key.lowercase()})
   else->r.sortedBy{it.key.lowercase()}}}
  unknown+rest}}
 val state=rememberLazyListState();val scope=rememberCoroutineScope()
 val showRail=settings.artistSort=="title"
 Box{
  LazyColumn(modifier=Modifier.padding(start=Edge,end=if(showRail)40.dp else Edge)
    .yumaFadingEdge(scrolled=rememberListScrolled(state)),
   contentPadding=PaddingValues(top=8.dp,bottom=124.dp),state=state,
   verticalArrangement=Arrangement.spacedBy(8.dp)){
   items(artists,key={it.key}){(name,list)->
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp).yumaReveal("artist-$name").yumaScrollCurve()
     .clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){open(name)}
     .padding(horizontal=8.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
     if(name=="Artis Tidak Diketahui")
      Box(Modifier.size(48.dp).clip(CircleShape).glassBg(CircleShape,useHaze=false,subtle=true),
       contentAlignment=Alignment.Center){YumaIcon(R.drawable.yuma_person,MaterialTheme.colorScheme.onSurfaceVariant,22.dp)}
     else Cover(list.first(),Modifier.size(48.dp),24.dp,true)
     Spacer(Modifier.width(12.dp))
     Column(Modifier.weight(1f)){
      Text(name,fontSize=15.sp,fontWeight=FontWeight.SemiBold,lineHeight=20.sp)
      Text("${list.size} Lagu",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}}
  if(showRail)Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end=3.dp,top=8.dp,bottom=182.dp)){
   AlphaRail(listOf("0")+('A'..'Z').map{it.toString()}+listOf("#"),
    artists.map{if(it.key=="Artis Tidak Diketahui")"0" else letterOf(it.key)}.toSet()){letter->
    val idx=artists.indexOfFirst{(if(it.key=="Artis Tidak Diketahui")"0" else letterOf(it.key))==letter}
    if(idx>=0)scope.launch{state.animateScrollToItem(idx)}}}}
 }
fun storageCapacity(path:String):String{
 return try{val st=android.os.StatFs(path)
  val total=st.totalBytes;val used=total-st.availableBytes
  "${fmtSize(used).replace('.',',')} / ${fmtSize(total).replace('.',',')}"}catch(e:Exception){"-"}}
fun storageRoots(sorted:List<Song>):List<String>{
 val roots=sorted.mapNotNull{val p=it.path
  when{p.startsWith("/storage/emulated/0")->"/storage/emulated/0"
   p.startsWith("/storage/")->p.split("/").take(3).joinToString("/")
   p.startsWith("/sdcard")->"/storage/emulated/0"
   else->null}}.distinct().sorted()
 return if(roots.isEmpty())listOf("/storage/emulated/0") else roots}
@Composable fun FolderCard(name:String,list:List<Song>,accent:Color,settings:Settings,
 actions:Actions,open:(String)->Unit){
 var menu by remember{mutableStateOf(false)}
 Row(Modifier.fillMaxWidth().yumaReveal("folder-$name")
  .padding(start=12.dp,end=4.dp,top=6.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
  Row(Modifier.weight(1f).noRippleClick{open(name)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
   Icon(Icons.Outlined.Folder,null,tint=MaterialTheme.colorScheme.onSurfaceVariant,
    modifier=Modifier.size(20.dp))
   Spacer(Modifier.width(12.dp))
   Column{
    Text(File(name).name.ifBlank{name},fontSize=14.5.sp,fontWeight=FontWeight.Bold,
     maxLines=1,overflow=TextOverflow.Ellipsis)
    Text("${list.size} Lagu",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
  DotBtn(label="Opsi folder"){menu=true}}
 if(menu)FloatSheet(File(name).name.ifBlank{name},{menu=false}){
  MenuRow(Icons.Outlined.PlayArrow,"Putar Semua",accent){
   menu=false;if(list.isNotEmpty())actions.play(list,0)}
  MenuRow(Icons.Outlined.Shuffle,"Putar Acak",accent){
   menu=false;if(list.isNotEmpty())actions.play(list.shuffled(),0)}
  MenuRow(Icons.Outlined.PlaylistPlay,"Putar Berikutnya",accent){
   menu=false;list.firstOrNull()?.let{actions.playNext(it)}}}
}
@Composable fun StorageCard(root:String,onClick:()->Unit){
 val internal=root.startsWith("/storage/emulated")
 Row(Modifier.fillMaxWidth().yumaReveal("storage-$root").clip(RoundedCornerShape(16.dp))
  .glassBg(RoundedCornerShape(16.dp),useHaze=false,subtle=true)
  .noRippleClick{onClick()}.padding(start=12.dp,end=10.dp,top=12.dp,bottom=12.dp),
  verticalAlignment=Alignment.CenterVertically){
  Icon(if(internal)Icons.Outlined.Storage else Icons.Outlined.SdCard,null,
   tint=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(20.dp))
  Spacer(Modifier.width(12.dp))
  Column(Modifier.weight(1f)){
   Text(if(internal)"Penyimpanan Internal" else "Kartu SD",fontSize=14.5.sp,fontWeight=FontWeight.Bold)
   Text(storageCapacity(root),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
  Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)}}
@Composable fun FolderList(sorted:List<Song>,accent:Color,settings:Settings,actions:Actions,
 openFolder:(String)->Unit,openStorage:(String)->Unit){
 val roots=storageRoots(sorted)
 val internalRoot=roots.firstOrNull{it.startsWith("/storage/emulated")}?:roots.first()
 val folders=remember(sorted){sorted
  .groupBy{File(it.path).parent?:"/"}.entries.sortedBy{it.key.lowercase()}}
 val listState=rememberLazyListState()
 LazyColumn(state=listState,modifier=Modifier.padding(horizontal=Edge)
   .yumaFadingEdge(scrolled=rememberListScrolled(listState)),
  contentPadding=PaddingValues(top=8.dp,end=20.dp,bottom=124.dp),
  verticalArrangement=Arrangement.spacedBy(8.dp)){
  items(roots,key={it}){root->StorageCard(root){openStorage(root)}}
  items(folders,key={it.key}){(name,list)->
   FolderCard(name,list,accent,settings,actions,openFolder)}}
}
@Composable fun PlaylistScreen(playlists:List<Playlist>,sorted:List<Song>,settings:Settings,accent:Color,
 open:(String)->Unit,onScan:()->Unit,onCreate:()->Unit,onImport:()->Unit){
 Column{
  Row(Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,bottom=12.dp),
   horizontalArrangement=Arrangement.spacedBy(10.dp)){
   Row(Modifier.weight(1f).clip(RoundedCornerShape(99.dp)).background(accent)
    .noRippleClick{onCreate()}.padding(vertical=13.dp),horizontalArrangement=Arrangement.Center,
    verticalAlignment=Alignment.CenterVertically){
    YumaIcon(R.drawable.yuma_add,if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White,19.dp)
    Spacer(Modifier.width(7.dp))
    Text("Buat Baru",fontSize=14.5.sp,fontWeight=FontWeight.ExtraBold,
     color=if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White)}
   Row(Modifier.weight(1f).clip(ShapePill)
    .glassBg(ShapePill,useHaze=false,subtle=true)
    .noRippleClick{onImport()}.padding(vertical=13.dp),horizontalArrangement=Arrangement.Center,
    verticalAlignment=Alignment.CenterVertically){
    Icon(Icons.Outlined.FileDownload,null,Modifier.size(19.dp))
    Spacer(Modifier.width(7.dp))
    Text("Impor",fontSize=14.5.sp,fontWeight=FontWeight.ExtraBold)}}
 if(playlists.isEmpty()){
  Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,
   horizontalAlignment=Alignment.CenterHorizontally){
   Icon(Icons.Outlined.Inventory2,null,Modifier.size(72.dp),
    tint=MaterialTheme.colorScheme.onSurfaceVariant)
   Spacer(Modifier.height(14.dp))
   Text("Belum ada daftar putar",fontWeight=FontWeight.Bold,fontSize=17.sp)
   Spacer(Modifier.height(16.dp))
   Button(onClick=onScan,shape=ShapePill,
    modifier=Modifier.height(48.dp).padding(horizontal=8.dp)){
    Icon(Icons.Outlined.Refresh,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp))
    Text("Pindai Musik",fontWeight=FontWeight.Bold)}}
 }else{
  val listState=rememberLazyListState()
  LazyColumn(state=listState,modifier=Modifier.padding(horizontal=Edge)
    .yumaFadingEdge(scrolled=rememberListScrolled(listState)),
   contentPadding=PaddingValues(top=8.dp,bottom=188.dp),
   verticalArrangement=Arrangement.spacedBy(8.dp)){
  items(playlists,key={it.name}){pl->
   val list=pl.ids.mapNotNull{id->sorted.firstOrNull{it.id.toString()==id}}
   Row(Modifier.fillMaxWidth().yumaReveal("playlist-${pl.name}")
    .noRippleClick{open(pl.name)}.padding(horizontal=12.dp,vertical=8.dp),
    verticalAlignment=Alignment.CenterVertically){
    if(list.isNotEmpty())CoverSize(list.first(),48.dp,12.dp,true)
    else Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
     .glassBg(CircleShape,useHaze=false,subtle=true),contentAlignment=Alignment.Center){
     YumaIcon(R.drawable.yuma_queue_music,MaterialTheme.colorScheme.onSurfaceVariant,24.dp)}
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)){
     Text(pl.name,fontWeight=FontWeight.Bold,fontSize=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text("${list.size} lagu",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)}}}
  }
 }
}
@Composable fun BigPlayPills(list:List<Song>,accent:Color,actions:Actions){
 Row(Modifier.fillMaxWidth().padding(start=6.dp,end=6.dp,top=24.dp,bottom=6.dp),
  horizontalArrangement=Arrangement.spacedBy(12.dp)){
  listOf(Triple("Putar Semua",Icons.Outlined.PlayArrow,accent) to
    {if(list.isNotEmpty())actions.play(list,0)},
   Triple("Acak",Icons.Outlined.Shuffle,MaterialTheme.colorScheme.surfaceContainer) to
    {if(list.isNotEmpty())actions.play(list.shuffled(),0)}).forEach{(t,act)->
   Row(Modifier.weight(1f).height(52.dp)
    .graphicsLayer{alpha=if(list.isNotEmpty())1f else .38f}
    .clip(ShapePill)
    .then(if(t.first=="Putar Semua")Modifier.background(accent)
     else Modifier.glassBg(ShapePill,useHaze=false,subtle=true))
    .noRippleClick(enabled=list.isNotEmpty()){act()}.padding(vertical=12.dp,horizontal=20.dp),
    horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
    val onAccent=t.first=="Putar Semua"&&accent.luminance()>0.45f
    Icon(t.second,null,Modifier.size(20.dp),
     tint=if(t.first=="Putar Semua")(if(onAccent)Color(0xFF171310) else Color.White)
      else MaterialTheme.colorScheme.onSurface)
    Spacer(Modifier.width(10.dp))
    Text(t.first,fontSize=15.sp,fontWeight=FontWeight.Bold,
     color=if(t.first=="Putar Semua")(if(onAccent)Color(0xFF171310) else Color.White)
      else MaterialTheme.colorScheme.onSurface)}}}}
@Composable fun DetailScreen(detail:Pair<String,String>,sorted:List<Song>,allSongs:List<Song>,
 hidden:Set<String>,playlists:List<Playlist>,current:Song?,playing:Boolean,accent:Color,
 settings:Settings,onSettings:(Settings)->Unit,actions:Actions,sa:SongActions,
 openDetail:(String,String)->Unit,onDeletePlaylist:(String)->Unit,
 onTogglePlaylistSong:(String,Song)->Unit,onRestore:(String)->Unit,onRestoreAll:()->Unit,
 onReorderPlaylist:(String,Int,Int)->Unit={_,_,_->},query:String=""){
 val haptics=LocalYumaHaptics.current
 val (type,value)=detail
 val list=when(type){
  "album"->sorted.filter{it.album==value}
  "artist"->sorted.filter{it.artist==value}
  "folder"->sorted.filter{(File(it.path).parent?:"/")==value}
  "playlist"->{val ids=playlists.firstOrNull{it.name==value}?.ids?:emptyList()
   ids.mapNotNull{id->sorted.firstOrNull{it.id.toString()==id}}}
  "hidden"->allSongs.filter{it.id.toString() in hidden&&(query.isBlank()||it.title.contains(query,true)||it.artist.contains(query,true))}
  "quality"->sorted.filter{qualityOf(it)==value}
  else->emptyList()}
 var selectMode by remember(detail){mutableStateOf(false)}
 var selected by remember(detail){mutableStateOf<Set<Long>>(emptySet())}
 var folded by remember(detail){mutableStateOf(false)}
 var showAddSongs by remember{mutableStateOf(false)}
 var confirmDeletePl by remember{mutableStateOf(false)}
 BackHandler(enabled=selectMode){selectMode=false;selected=emptySet()}
 val storageFolders=remember(sorted,value){sorted.filter{it.path.startsWith(value)}
  .groupBy{File(it.path).parent?:"/"}.entries.sortedBy{it.key.lowercase()}}
 // State geser urutan daftar putar: harus di composable, bukan di
 // LazyListScope.
 val listState=rememberLazyListState()
 val plReorder=rememberReorderableLazyListState(listState){from,to->
  val fi=list.indexOfFirst{it.id==(from.key as? Long ?: -1L)}
  val ti=list.indexOfFirst{it.id==(to.key as? Long ?: -1L)}
  if(fi>=0&&ti>=0&&fi!=ti)onReorderPlaylist(value,fi,ti)}
 Box{
 LazyColumn(state=listState,modifier=Modifier.padding(horizontal=Edge)
   .yumaFadingEdge(scrolled=rememberListScrolled(listState)),
  contentPadding=PaddingValues(top=8.dp,bottom=124.dp)){
  item{
   when(type){
    "artist"->{
     Column(Modifier.fillMaxWidth().padding(top=18.dp,start=16.dp,end=16.dp,bottom=4.dp),horizontalAlignment=Alignment.CenterHorizontally){
      if(value=="Artis Tidak Diketahui"||list.isEmpty())
       Box(Modifier.size(134.dp).clip(CircleShape).glassBg(CircleShape,useHaze=false,subtle=true),
        contentAlignment=Alignment.Center){Icon(Icons.Outlined.MusicNote,null,Modifier.size(52.dp))}
      else Cover(list.first(),Modifier.size(134.dp),67.dp,true,384)
      Spacer(Modifier.height(18.dp))
      Text(value,fontWeight=FontWeight.Bold,fontSize=19.sp,
       textAlign=androidx.compose.ui.text.style.TextAlign.Center)}
     Row(Modifier.fillMaxWidth().padding(start=8.dp,end=8.dp,top=12.dp,bottom=6.dp),
      verticalAlignment=Alignment.CenterVertically){
      Row(Modifier.clip(RoundedCornerShape(12.dp))
       .noRippleClick{if(list.isNotEmpty())actions.play(list.shuffled(),0)}
       .padding(horizontal=6.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
       Icon(Icons.Outlined.Shuffle,null,Modifier.size(23.dp))
       Spacer(Modifier.width(12.dp))
       Text("Acak",fontSize=15.sp,fontWeight=FontWeight.Bold)}
      Spacer(Modifier.weight(1f))
      Text(if(folded)"Bentang" else "Lipat",Modifier.clip(RoundedCornerShape(12.dp))
       .noRippleClick{folded=!folded}.padding(horizontal=6.dp,vertical=8.dp),
       fontSize=14.5.sp,fontWeight=FontWeight.SemiBold)}}
    "album"->{
     Column(Modifier.fillMaxWidth().padding(top=24.dp,start=16.dp,end=16.dp,bottom=4.dp),horizontalAlignment=Alignment.CenterHorizontally){
      Box(Modifier.widthIn(max=292.dp).fillMaxWidth(0.86f).aspectRatio(1f)){
       if(list.isNotEmpty())Cover(list.first(),
        Modifier.fillMaxSize().shadow(24.dp,RoundedCornerShape(24.dp))
         .border(0.5.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=.22f),RoundedCornerShape(24.dp)),24.dp,true,768)
       Box(Modifier.width(15.dp).fillMaxHeight().clip(RoundedCornerShape(topStart=24.dp,bottomStart=24.dp))
        .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha=.72f),
         Color.Black.copy(alpha=.28f),Color.Transparent))))}
      Spacer(Modifier.height(14.dp))
      YumaDotIndicator(list.size.coerceAtMost(12),0,accent)
      Spacer(Modifier.height(16.dp))
      Text(value,fontWeight=FontWeight.ExtraBold,fontSize=22.sp,
       textAlign=androidx.compose.ui.text.style.TextAlign.Center)
      Spacer(Modifier.height(7.dp))
      Text(list.firstOrNull()?.artist?:"Artis Album Tidak Diketahui",
       color=accent,fontSize=14.5.sp,fontWeight=FontWeight.SemiBold,
       textAlign=androidx.compose.ui.text.style.TextAlign.Center)
      Spacer(Modifier.height(9.dp))
      Text(list.firstOrNull()?.let{"${extOf(it).uppercase()} · ${qualityOf(it)} · ±${bitrateKbps(it)} kbps"}?:"",
       color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.5.sp,fontWeight=FontWeight.Medium)}
     BigPlayPills(list,accent,actions)
     Row(Modifier.fillMaxWidth().padding(start=6.dp,end=6.dp,top=14.dp,bottom=10.dp)){
      listOf("${list.size}" to "Lagu",fmtLong(list.sumOf{it.duration}) to "Durasi",
       (list.maxOfOrNull{it.year}?.takeIf{it>0}?.toString()?:"-") to "Tahun").forEach{(v,k)->
       Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
        Text(v,fontWeight=FontWeight.Bold,fontSize=16.5.sp)
        Spacer(Modifier.height(4.dp))
        Text(k,fontSize=13.sp,fontWeight=FontWeight.Medium,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}}
    "folder"->{
     Text(value,fontWeight=FontWeight.Bold,fontSize=14.5.sp)
     Text("${list.size} lagu · ${fmtSize(list.sumOf{it.size})} · ${fmtLong(list.sumOf{it.duration})}",
      color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)
     BigPlayPills(list,accent,actions)}
    "storage"->{
     Text(value,fontWeight=FontWeight.Bold,fontSize=14.5.sp)
     Text("Terpakai ${storageCapacity(value)}",color=MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize=13.sp);Spacer(Modifier.height(12.dp))}
    "playlist"->{
     Column(Modifier.fillMaxWidth().padding(top=14.dp,start=8.dp,end=8.dp,bottom=2.dp),horizontalAlignment=Alignment.CenterHorizontally){
      Text(value,fontWeight=FontWeight.ExtraBold,fontSize=23.sp,
       textAlign=androidx.compose.ui.text.style.TextAlign.Center)
      Text("${list.size} lagu · ${fmt(list.sumOf{it.duration})}",
       color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.5.sp)}
     BigPlayPills(list,accent,actions)
     Button(onClick={showAddSongs=true},modifier=Modifier.fillMaxWidth().height(48.dp),
      shape=ShapePill){Text("Tambah Lagu",fontWeight=FontWeight.Bold)}
     if(list.isEmpty())Text("Daftar putar ini masih kosong. Ketuk Tambah Lagu untuk mengisinya.",
      Modifier.padding(vertical=14.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
    "hidden"->{
     if(list.isNotEmpty())Row(verticalAlignment=Alignment.CenterVertically){
      Text("${list.size} lagu",Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurfaceVariant)
      TextButton(onClick=onRestoreAll){Text("Tampilkan Semua",color=accent)}}
     if(list.isEmpty())Text("Tidak ada lagu tersembunyi.",
      Modifier.padding(vertical=20.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
   }
  }
  if(type=="storage"){
   items(storageFolders,key={it.key}){(name,fl)->
    Column{FolderCard(name,fl,accent,settings,actions){openDetail("folder",it)}
     Spacer(Modifier.height(12.dp))}}
  }else if(!(type=="artist"&&folded)){
   // Daftar putar: urutan bisa digeser dan langsung disimpan ke Room.
   // Jenis lain tetap baris biasa.
   itemsIndexed(list,key={i,song->if(type=="playlist")song.id else "$i-${song.id}"}){i,song->
    if(type=="playlist"){
     ReorderableItem(plReorder,key=song.id,enabled=!selectMode){_ ->
      val h=LocalYumaHaptics.current
      SongRow(song,song.id==current?.id,playing,accent,settings,onSettings,actions,sa,
       onClick={if(selectMode)selected=if(song.id in selected)selected-song.id else selected+song.id
        else actions.play(list,i)},
       selectMode=selectMode,picked=song.id in selected,
       onPick={selectMode=true;selected=setOf(it.id)},
       trailingX=sa.removeFromPlaylist,
       dragHandle={DragHandleCell(Modifier.draggableHandle(
        onDragStarted={h.longPress()},onDragStopped={h.segmentTick()}))})}
    }else{
    SongRow(song,song.id==current?.id,playing,accent,settings,onSettings,actions,sa,
     onClick={if(selectMode)selected=if(song.id in selected)selected-song.id else selected+song.id
      else if(type!="hidden")actions.play(list,i)},
     selectMode=selectMode,picked=song.id in selected,
     onPick={selectMode=true;selected=setOf(it.id)},
     number=if(type=="album")i+1 else null,
     trailingX=when(type){
      "playlist"->({s:Song->sa.removeFromPlaylist?.invoke(s)})
      "hidden"->null
      else->null})}
    if(type=="hidden")Row(Modifier.fillMaxWidth().padding(start=72.dp,bottom=6.dp)){
     TextButton(onClick={onRestore(song.id.toString())}){Text("Tampilkan",color=accent)}}}
  }
  item{
   when(type){
    "artist"->{
     val albums=remember(list){list.groupBy{it.album}.entries.sortedBy{it.key.lowercase()}}
     if(albums.isNotEmpty()){
      Text("Album",Modifier.padding(start=8.dp,top=26.dp,bottom=8.dp),fontWeight=FontWeight.ExtraBold,fontSize=16.5.sp)
      albums.forEach{(alb,al)->
       Row(Modifier.fillMaxWidth().heightIn(min=72.dp).yumaReveal("detail-album-$alb")
        .clip(RoundedCornerShape(12.dp))
        .noRippleClick{openDetail("album",alb)}.padding(horizontal=8.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically){
        Cover(al.first(),Modifier.size(58.dp),10.dp,true);Spacer(Modifier.width(14.dp))
        Column{Text(alb,fontWeight=FontWeight.Bold,fontSize=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
         Text(value,fontSize=12.5.sp,lineHeight=17.5.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
         Text("${al.size} Lagu",fontSize=12.5.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}}}
    "album"->{
     Text("Artis yang Berpartisipasi",Modifier.padding(start=8.dp,top=28.dp,bottom=6.dp),
      fontWeight=FontWeight.Bold,fontSize=14.5.sp,color=accent)
     remember(list){list.groupBy{it.artist}.entries.sortedBy{it.key.lowercase()}}.forEach{(art,al)->
      Row(Modifier.fillMaxWidth().heightIn(min=72.dp).yumaReveal("detail-artist-$art")
       .clip(RoundedCornerShape(12.dp))
       .clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){openDetail("artist",art)}
       .padding(horizontal=8.dp,vertical=8.dp),
       verticalAlignment=Alignment.CenterVertically){
       Cover(al.first(),Modifier.size(52.dp),26.dp,true);Spacer(Modifier.width(14.dp))
       Column{Text(art,fontWeight=FontWeight.Bold,lineHeight=20.sp)
        Text("${al.size} Lagu",fontSize=12.5.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}}
    "playlist"->{
     Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
      Text("Hapus Daftar Putar",Modifier.padding(top=22.dp,bottom=6.dp)
       .clip(RoundedCornerShape(99.dp)).noRippleClick{confirmDeletePl=true}
       .padding(horizontal=18.dp,vertical=12.dp),
       color=Color(0xFFFF8A80),fontSize=14.5.sp,fontWeight=FontWeight.ExtraBold)}}
   }
  }
 }
 if(selectMode)Box(Modifier.align(Alignment.BottomCenter).padding(bottom=100.dp)){
  val picks=list.filter{it.id in selected}
  BulkBar(selected.size,list.isNotEmpty()&&selected.size==list.size,accent,
   onClose={selectMode=false;selected=emptySet()},
   onAll={selected=if(selected.size==list.size)emptySet() else list.map{it.id}.toSet()},
   onPlay={if(picks.isNotEmpty()){actions.play(picks,0);selectMode=false;selected=emptySet()}},
   onNext={picks.asReversed().forEach{actions.playNext(it)};selectMode=false;selected=emptySet()},
   onDelete={sa.bulkDelete(picks);selectMode=false;selected=emptySet()})}
 }
 if(showAddSongs)FloatSheet("Tambah Lagu",{showAddSongs=false}){
  val ids=playlists.firstOrNull{it.name==value}?.ids?:emptyList()
  Column{
   sorted.forEach{song->
    RadioRow("${song.title} — ${song.artist}",song.id.toString() in ids){
     onTogglePlaylistSong(value,song)}}}}
 if(confirmDeletePl)FloatSheet("Hapus daftar putar?",{confirmDeletePl=false}){
  Text("\"$value\" akan dihapus. Lagu di dalamnya tidak ikut terhapus.")
  Spacer(Modifier.height(16.dp))
  Button(onClick={haptics.confirm();confirmDeletePl=false;onDeletePlaylist(value)},
   modifier=Modifier.fillMaxWidth().height(48.dp),shape=ShapePill,
   colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFE5534B))){
   Text("Hapus",fontWeight=FontWeight.Bold)}
  Spacer(Modifier.height(8.dp))
  OutlinedButton(onClick={confirmDeletePl=false},modifier=Modifier.fillMaxWidth().height(48.dp),
   shape=ShapePill){Text("Batal")}}
}
// ---------- Sumber Media (Pindai) ----------
@Composable fun ScanScreen(ctx:Context,prefs:SharedPreferences,songs:List<Song>,granted:Boolean,
 onRequestPerm:()->Unit,settings:Settings,onSettings:(Settings)->Unit,actions:Actions,
 onChanged:()->Unit){
 var scanning by remember{mutableStateOf(false)}
 var progress by remember{mutableFloatStateOf(0f)}
 var status by remember{mutableStateOf("")}
 val scope=rememberCoroutineScope()
 var custom by remember{mutableStateOf(prefs.getStringSet("customFolders",emptySet())!!.toSet())}
 var blocked by remember{mutableStateOf(prefs.getStringSet("blockedFolders",emptySet())!!.toSet())}
 var showCustom by remember{mutableStateOf(false)}
 var showBlocked by remember{mutableStateOf(false)}
 fun saveCustom(v:Set<String>){custom=v;prefs.edit().putStringSet("customFolders",v).apply();onChanged()}
 fun saveBlocked(v:Set<String>){blocked=v;prefs.edit().putStringSet("blockedFolders",v).apply();onChanged()}
 val scrollState=rememberScrollState()
 Column(Modifier.verticalScroll(scrollState)
   .padding(start=Edge,end=Edge,top=8.dp)
   .yumaFadingEdge(scrolled=rememberScrollScrolled(scrollState)),
  verticalArrangement=Arrangement.spacedBy(8.dp)){
  GroupCard(padV=12.dp){
SettingSwitch("Gunakan Penyimpanan Media Android",settings.scanMedia){
    onSettings(settings.copy(scanMedia=it))}
var extGranted by remember{mutableStateOf(
if(Build.VERSION.SDK_INT>=30)Environment.isExternalStorageManager() else granted)}
LaunchedEffect(Unit){while(true){delay(1000)
extGranted=if(Build.VERSION.SDK_INT>=30)Environment.isExternalStorageManager() else granted}}
Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
Box(Modifier.weight(1f)){MenuRow(Icons.Outlined.CreateNewFolder,"Folder Kustom"){showCustom=true}}
   Box(Modifier.weight(1f)){
   MenuRow(Icons.Outlined.OpenInNew,"Izin Eksternal",
    trailing={Text(if(extGranted)"Aktif" else "Belum aktif",style=MaterialTheme.typography.bodyMedium,
     color=if(extGranted)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)}){
    try{
     if(Build.VERSION.SDK_INT>=30&&!Environment.isExternalStorageManager())
      ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
       Uri.parse("package:"+ctx.packageName)))
     else ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.parse("package:"+ctx.packageName)))
    }catch(e:Exception){
     try{ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.parse("package:"+ctx.packageName)))}catch(e2:Exception){}}}}}
custom.sorted().forEach{path->
Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
Icon(Icons.Outlined.Folder,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
Spacer(Modifier.width(14.dp))
Column(Modifier.weight(1f)){
Text(File(path).name,fontWeight=FontWeight.SemiBold)
Text(path,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)}
IconButton(onClick={saveCustom(custom-path)}){
Icon(Icons.Outlined.Close,null,modifier=Modifier.size(20.dp))}}}
   SettingSwitch("Jangan Pindai Audio Kurang dari 60 Detik",settings.minDurSec>=60){
    onSettings(settings.copy(minDurSec=if(it)60 else 0))}
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
Box(Modifier.weight(1f)){MenuRow(Icons.Outlined.Refresh,if(scanning)"Memindai…" else "Mulai Pindai",bottomPad=0.dp){
if(!scanning){
if(!granted){onRequestPerm()}
scanning=true;progress=0f;actions.rescan()
scope.launch{while(progress<1f){delay(110);progress=(progress+0.07f).coerceAtMost(1f)
status="Memeriksa berkas… ${(progress*100).toInt()}%"}
scanning=false;status="Selesai: ${songs.size} lagu."}}}}
Box(Modifier.weight(1f)){MenuRow(Icons.Outlined.Block,"Folder Diblokir",bottomPad=0.dp,trailing={Text("${blocked.size} folder",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}){showBlocked=true}}}
if(scanning||progress>0f||status.isNotBlank())Spacer(Modifier.height(8.dp))
if(scanning||progress>0f){
Box(Modifier.fillMaxWidth().height(8.dp).clip(ShapePill)
.background(MaterialTheme.colorScheme.surfaceContainer)){
Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(ShapePill)
.background(MaterialTheme.colorScheme.primary))
if(scanning)YumaShimmerLines(Modifier.fillMaxSize(),1)}
if(status.isNotBlank())Text(status,Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),style=MaterialTheme.typography.bodyMedium,
color=MaterialTheme.colorScheme.onSurfaceVariant)}
  }}
Spacer(Modifier.height(178.dp))
 if(showCustom)FloatSheet("Tambahkan Folder Kustom",{showCustom=false}){
  val candidates=(songs.mapNotNull{File(it.path).parent}.distinct()+
   listOf("/storage/emulated/0/Music","/storage/emulated/0/Telegram","/storage/emulated/0/Download"))
   .distinct().sorted()
  Column{
   candidates.forEach{path->
    RadioRow(path,path in custom){saveCustom(if(path in custom)custom-path else custom+path)}}}}
 if(showBlocked)FloatSheet("Folder Diblokir",{showBlocked=false}){
  Text("Folder yang ditandai tidak ikut dipindai.",style=MaterialTheme.typography.bodyMedium,
   color=MaterialTheme.colorScheme.onSurfaceVariant)
  Spacer(Modifier.height(8.dp))
  val candidates=(songs.mapNotNull{File(it.path).parentFile?.name}.distinct()+
   listOf("Rekaman Panggilan","Unduhan Browser")).distinct().sorted()
  Column{
   candidates.forEach{name->
    RadioRow(name,name in blocked){saveBlocked(if(name in blocked)blocked-name else blocked+name)}}}}
}
// Warna dasar ambient dari aksen sampul: hue sama, saturasi dan terang
// diturunkan supaya cocok jadi latar gelap (padanan darkMuted Yuma/Salt).
// Dipakai background pemutar supaya dasar layar tetap senada dengan sampul,
// bukan hitam rata #141517.
private fun darkMuted(c:Color):Color{
 val hsv=FloatArray(3)
 android.graphics.Color.colorToHSV(c.toArgb(),hsv)
 hsv[1]=(hsv[1]*.55f).coerceIn(0f,1f)
 hsv[2]=(hsv[2]*.30f).coerceIn(0f,1f)
 return Color(android.graphics.Color.HSVToColor(hsv))}

// ---------- Mini player kapsul + layar putar ----------
@Composable fun MiniPlayer(s:Song,playing:Boolean,pos:State<Long>,dur:State<Long>,accent:Color,settings:Settings,
 actions:Actions,onOpen:()->Unit){
 // Seperti Salt: mini player stay, tidak mengikuti jari sama sekali.
 // Gestur samping melewati ambang ganti lagu, geser naik membuka pemutar.
 var dragX by remember{mutableFloatStateOf(0f)}
 var dragY by remember{mutableFloatStateOf(0f)}
 val shape=RoundedCornerShape(if(settings.miniClassic)24.dp else 99.dp)
 Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
  .padding(start=12.dp,end=12.dp,bottom=12.dp).fillMaxWidth().height(68.dp)
  .shadow(16.dp,shape).clip(shape)
  // Kapsul glass tembus: tint tipis, daftar di belakang kelihatan samar.
  .glassBg(shape,subtle=true)
  .pointerInput(Unit){detectDragGestures(
   onDragStart={dragX=0f;dragY=0f},
   onDragEnd={
    if(kotlin.math.abs(dragX)>kotlin.math.abs(dragY)&&kotlin.math.abs(dragX)>90f){
     if(dragX<0)actions.next() else actions.prev()}
    else if(dragY<-45f)onOpen()
    dragX=0f;dragY=0f},
   onDragCancel={dragX=0f;dragY=0f}){change,d->
   change.consume();dragX+=d.x;dragY+=d.y}}
  .noRippleClick{onOpen()}){
  // Sampul kiri, judul + progres tipis di tengah, play dan next di kanan.
  // Padding kiri 12 sama dengan padding kanan 12, isi sejajar tengah.
  Row(Modifier.fillMaxSize().padding(start=12.dp,end=12.dp),verticalAlignment=Alignment.CenterVertically){
   Cover(s,Modifier.size(44.dp),if(settings.miniClassic)12.dp else 22.dp,true,192)
   Spacer(Modifier.width(12.dp))
   Column(Modifier.weight(1f)){
    // Artis di atas warna aksen dynamic.
    Text(s.artist,color=accent,fontSize=11.5.sp,fontWeight=FontWeight.SemiBold,
     maxLines=1,overflow=TextOverflow.Ellipsis)
    Spacer(Modifier.height(4.dp))
    // Bar progres tipis di tengah, aksen, bergerak real-time.
    Box(Modifier.fillMaxWidth().height(2.5.dp).clip(ShapePill)
     .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.22f))){
     val p=pos.value;val d=dur.value
     Box(Modifier.fillMaxWidth(if(d>0)(p.toFloat()/d).coerceIn(0f,1f) else 0f)
      .fillMaxHeight().clip(ShapePill).background(accent))}
    Spacer(Modifier.height(4.dp))
    // Judul lagu di bawah, lebih kecil, warna putih.
    Text(if(settings.showFileName)File(s.path).name else s.title,color=Color.White,
     fontWeight=FontWeight.Bold,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)}
   Spacer(Modifier.width(8.dp))
   GlassIconBtn(size=48.dp,accent=accent,iconSize=22.dp,
    tint=if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White,
    label=if(playing)"Jeda" else "Putar",
    icon=if(playing)Icons.Outlined.Pause else Icons.Outlined.PlayArrow){actions.toggle()}
   Spacer(Modifier.width(8.dp))
   GlassIconBtn(size=48.dp,iconSize=24.dp,label="Lagu berikutnya",
    tint=MaterialTheme.colorScheme.onSurface,icon=Icons.Outlined.SkipNext){actions.next()}
  }}
}
@Composable fun SleepChoices(sleepEnd:Long,sleepEndOfTrack:Boolean,actions:Actions,onDone:()->Unit){
 val remainMin=if(sleepEnd>0)((sleepEnd-System.currentTimeMillis())/60_000).coerceAtLeast(0) else 0
 Column{
  Text(when{sleepEndOfTrack->"Berhenti di akhir lagu"
    sleepEnd>0->"Aktif, ±$remainMin menit lagi"
    else->"Mati"},color=MaterialTheme.colorScheme.onSurfaceVariant)
  Spacer(Modifier.height(10.dp))
  YumaChipBar{
   listOf(0 to "Mati",5 to "5 mnt",15 to "15 mnt",30 to "30 mnt").forEach{(m,label)->
    SimChip(selected=(m==0&&sleepEnd==0L&&!sleepEndOfTrack),onClick={actions.setSleep(m);onDone()},label={Text(label)})}}
  Spacer(Modifier.height(8.dp))
  YumaChipBar{
   listOf(45 to "45 mnt",60 to "60 mnt",90 to "90 mnt",-1 to "Akhir lagu").forEach{(m,label)->
    SimChip(selected=(m==-1&&sleepEndOfTrack),onClick={actions.setSleep(m);onDone()},label={Text(label)})}}
 }
}
// Flowing Light: arsitektur dari hasil bedah Salt (Dynamic Flowing Light),
// kode ditulis sendiri. Buffer bitmap kecil (layar/20+58), cover digambar
// 3x putar berlawanan 100/70/40 dtk saturasi 2.5, overlay hitam 32%+10%,
// blur radius 25 di buffer kecil, frame lama dicampur alpha 64, mesh warp
// 5x5, upscale ke sheet, redraw 42ms, crossfade ganti lagu 500ms.
class FlowingLightView(ctx:Context):android.view.View(ctx){
 private var artwork:android.graphics.Bitmap?=null
 private var baseColor=android.graphics.Color.BLACK
 private var buffer:android.graphics.Bitmap?=null
 private var prevFrame:android.graphics.Bitmap?=null
 private var meshSrc:android.graphics.Bitmap?=null
 private var prevValid=false
 private var snapshot:android.graphics.Bitmap?=null
 private var fadeStart=0L
 private var paused=false
 private var mesh=FloatArray(72)
 private val bufferCanvas=android.graphics.Canvas()
 private val prevCanvas=android.graphics.Canvas()
 private val satPaint=android.graphics.Paint(
  android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG).apply{
  colorFilter=android.graphics.ColorMatrixColorFilter(
   android.graphics.ColorMatrix().apply{setSaturation(2.5f)})}
 private val overlayPaint=android.graphics.Paint()
 private val crushFilter=android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(
  floatArrayOf(1.3f,0f,0f,0f,-72f,0f,1.3f,0f,0f,-72f,0f,0f,1.3f,0f,-72f,0f,0f,0f,1f,0f)))
 private val meshPaint=android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
 private val finalPaint=android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
  .apply{colorFilter=crushFilter}
 private val fadePaint=android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
  .apply{colorFilter=crushFilter}
 private val prevPaint=android.graphics.Paint().apply{alpha=64}
 private val matrix=android.graphics.Matrix()
 private val fadeInterp=android.view.animation.PathInterpolator(0.42f,0f,0.58f,1f)//v33:ease-in-out, awal fade tidak nyentak
 private fun rotAnim(to:Float,dur:Long)=android.animation.ValueAnimator.ofFloat(0f,to).apply{
  duration=dur;interpolator=android.view.animation.LinearInterpolator()
  repeatCount=android.animation.ValueAnimator.INFINITE}
 private val anim1=rotAnim(360f,100_000L)
 private val anim2=rotAnim(-360f,70_000L)
 private val anim3=rotAnim(-360f,40_000L)
 fun setArtwork(bmp:android.graphics.Bitmap?){
  if(bmp==null||bmp===artwork)return
  snapshot=buffer?.let{try{it.copy(android.graphics.Bitmap.Config.ARGB_8888,false)}catch(e:Exception){null}}
  fadeStart=System.currentTimeMillis()
  artwork=bmp;prevValid=false
  var r=0L;var g=0L;var b=0L;var n=0
  for(yi in 0 until 5)for(xi in 0 until 5){
   val px=bmp.getPixel(((xi+0.5f)*bmp.width/5f).toInt().coerceIn(0,bmp.width-1),
    ((yi+0.5f)*bmp.height/5f).toInt().coerceIn(0,bmp.height-1))
   val a=android.graphics.Color.alpha(px)
   r+=android.graphics.Color.red(px)*a/255;g+=android.graphics.Color.green(px)*a/255
   b+=android.graphics.Color.blue(px)*a/255;n++}
  baseColor=if(n>0)android.graphics.Color.rgb((r/n).toInt(),(g/n).toInt(),(b/n).toInt())
   else android.graphics.Color.BLACK
  // Crush adaptif: cover terang (abu Number One) digelapkan kuat, cover
  // gelap neon (Delta Heavy) dibiarkan menyala, tidak ditelan hitam.
  val lum=(0.2126f*android.graphics.Color.red(baseColor)+
   0.7152f*android.graphics.Color.green(baseColor)+
   0.0722f*android.graphics.Color.blue(baseColor))/255f
  val t=((lum-0.18f)/0.30f).coerceIn(0f,1f)
  val diag=1f+0.15f*t;val off=-84f*t//v33:sampul terang di-crush lebih halus
  val cf=android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(
   floatArrayOf(diag,0f,0f,0f,off,0f,diag,0f,0f,off,0f,0f,diag,0f,off,0f,0f,0f,1f,0f)))
  finalPaint.colorFilter=cf;fadePaint.colorFilter=cf
  val rnd=kotlin.random.Random.Default
  for(row in 0..5)for(col in 0..5){
   val i=(row*6+col)*2
   val jx=if(col in 1..4)(rnd.nextFloat()-0.5f)*0.16f else 0f
   val jy=if(row in 1..4)(rnd.nextFloat()-0.5f)*0.16f else 0f
   mesh[i]=col/5f+jx;mesh[i+1]=row/5f+jy}
  listOf(anim1,anim2,anim3).forEach{if(!it.isStarted&&isAttachedToWindow&&!paused)it.start()}//v33:fase cahaya lanjut, tidak lompat saat ganti lagu
  invalidate()}
 fun setPaused(p:Boolean){
  if(paused==p)return;paused=p
  if(p)listOf(anim1,anim2,anim3).forEach{if(it.isStarted)it.pause()}
  else{listOf(anim1,anim2,anim3).forEach{if(it.isPaused)it.resume()
   else if(artwork!=null&&isAttachedToWindow)it.start()};invalidate()}}
 override fun onAttachedToWindow(){super.onAttachedToWindow()
  if(artwork!=null&&!paused)listOf(anim1,anim2,anim3).forEach{if(!it.isStarted)it.start()}
  invalidate()}
 override fun onDetachedFromWindow(){
  listOf(anim1,anim2,anim3).forEach{it.cancel()};super.onDetachedFromWindow()}
 private var blurPx=IntArray(0);private var blurTmp=IntArray(0)
 private val mverts=FloatArray(72);private val meshCanvas=android.graphics.Canvas()
 private fun boxBlur(src:IntArray,dst:IntArray,w:Int,h:Int,radius:Int,horizontal:Boolean){
  val div=radius*2+1
  fun px(x:Int,y:Int)=src[y.coerceIn(0,h-1)*w+x.coerceIn(0,w-1)]
  if(horizontal)for(y in 0 until h){
   var r=0;var g=0;var b=0
   for(k in -radius..radius){val c=px(k,y);r+=android.graphics.Color.red(c)
    g+=android.graphics.Color.green(c);b+=android.graphics.Color.blue(c)}
   for(x in 0 until w){
    dst[y*w+x]=android.graphics.Color.rgb(r/div,g/div,b/div)
    val add=px(x+radius+1,y);val sub=px(x-radius,y)
    r+=android.graphics.Color.red(add)-android.graphics.Color.red(sub)
    g+=android.graphics.Color.green(add)-android.graphics.Color.green(sub)
    b+=android.graphics.Color.blue(add)-android.graphics.Color.blue(sub)}}
  else for(x in 0 until w){
   var r=0;var g=0;var b=0
   for(k in -radius..radius){val c=px(x,k);r+=android.graphics.Color.red(c)
    g+=android.graphics.Color.green(c);b+=android.graphics.Color.blue(c)}
   for(y in 0 until h){
    dst[y*w+x]=android.graphics.Color.rgb(r/div,g/div,b/div)
    val add=px(x,y+radius+1);val sub=px(x,y-radius)
    r+=android.graphics.Color.red(add)-android.graphics.Color.red(sub)
    g+=android.graphics.Color.green(add)-android.graphics.Color.green(sub)
    b+=android.graphics.Color.blue(add)-android.graphics.Color.blue(sub)}}}
 private fun blurBuffer(bmp:android.graphics.Bitmap){
  val w=bmp.width;val h=bmp.height
  if(blurPx.size!=w*h){blurPx=IntArray(w*h);blurTmp=IntArray(w*h)}
  bmp.getPixels(blurPx,0,w,0,0,w,h)
  repeat(2){boxBlur(blurPx,blurTmp,w,h,25,true);boxBlur(blurTmp,blurPx,w,h,25,false)}
  bmp.setPixels(blurPx,0,w,0,0,w,h)}
 override fun onDraw(canvas:android.graphics.Canvas){
  val art=artwork?:return
  if(width==0||height==0||art.isRecycled)return
  val divisor=if(resources.configuration.densityDpi>=420)32f else 20f
  val bw=maxOf(1,(width/divisor+58f).roundToInt())
  val bh=maxOf(1,(height/divisor+58f).roundToInt())
  if(buffer==null||buffer!!.width!=bw||buffer!!.height!=bh){
   buffer=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888)
   prevFrame=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888)
   meshSrc=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888)
   prevValid=false;snapshot=null}
  val buf=buffer!!;bufferCanvas.setBitmap(buf);bufferCanvas.drawColor(baseColor)
  val square=maxOf(bw,bh)*1.3f;val scale=square/art.height
  val tx=-(square-bw)/2f;val ty=-(square-bh)/2f
  fun drawLayer(angle:Float,ox:Float,oy:Float,extraRotate:Boolean){
   matrix.reset();matrix.setScale(scale,scale)
   matrix.postRotate(angle,square/2f,square/2f);matrix.postTranslate(tx,ty)
   if(ox!=0f||oy!=0f)matrix.postTranslate(ox,oy)
   if(extraRotate)matrix.postRotate(angle,bw/2f,bh/2f)
   bufferCanvas.drawBitmap(art,matrix,satPaint)}
  drawLayer(anim1.animatedValue as? Float?:0f,0f,0f,false)
  drawLayer(anim2.animatedValue as? Float?:0f,-0.95f*bw,-0.7f*bh,false)
  drawLayer(anim3.animatedValue as? Float?:0f,-0.5f*bw,0.7f*bh,true)
  for(i in 0 until 36){mverts[i*2]=mesh[i*2]*bw;mverts[i*2+1]=mesh[i*2+1]*bh}
  val msrc=meshSrc!!;meshCanvas.setBitmap(msrc)
  meshCanvas.drawBitmap(buf,0f,0f,null);bufferCanvas.drawColor(baseColor)
  bufferCanvas.drawBitmapMesh(msrc,5,5,mverts,0,null,0,meshPaint)
  overlayPaint.color=0x66000000;bufferCanvas.drawRect(0f,0f,bw.toFloat(),bh.toFloat(),overlayPaint)
  overlayPaint.color=0x26000000;bufferCanvas.drawRect(0f,0f,bw.toFloat(),bh.toFloat(),overlayPaint)
  blurBuffer(buf)
  if(prevValid)bufferCanvas.drawBitmap(prevFrame!!,0f,0f,prevPaint)
  prevCanvas.setBitmap(prevFrame);prevCanvas.drawBitmap(buf,0f,0f,null);prevValid=true
  val dst=android.graphics.RectF(0f,0f,width.toFloat(),height.toFloat())
  val snap=snapshot
  val fadeP=if(snap!=null&&snap.width==bw&&snap.height==bh)
   fadeInterp.getInterpolation(((System.currentTimeMillis()-fadeStart)/1400f).coerceIn(0f,1f)) else 1f
  if(fadeP<1f&&snap!=null){
   fadePaint.alpha=(255*(1f-fadeP)).roundToInt()
   canvas.drawBitmap(snap,null,dst,fadePaint)
   finalPaint.alpha=(255*fadeP).roundToInt()
  }else{finalPaint.alpha=255;if(fadeP>=1f)snapshot=null}
  canvas.drawBitmap(buf,null,dst,finalPaint)
  if(isAttachedToWindow&&isShown&&!paused)postInvalidateDelayed(42L)}}
@Composable fun FlowingLightBg(song:Song,playing:Boolean){
 val ctx=LocalContext.current
 val key=coverKey(song,384);val base=key.substringBeforeLast('-')
 var bmp by remember(song.id){mutableStateOf<android.graphics.Bitmap?>(
  (CoverCache.map[key]?:CoverCache.map["$base-192"]?:CoverCache.map["$base-1024"])
   ?.asAndroidBitmap())}
 LaunchedEffect(song.id){
  if(bmp==null)bmp=withContext(Dispatchers.IO){Covers.bitmap(ctx,song,384)}}
 Box(Modifier.fillMaxSize()){
  AndroidView(factory={FlowingLightView(it)},update={it.setArtwork(bmp);it.setPaused(!playing)},
   modifier=Modifier.fillMaxSize())
  // YumaAmbientCanvas: sheen frosted halus di atas ambient sampul yang ada.
  Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
   Color.White.copy(alpha=.10f),Color.Transparent,Color.Black.copy(alpha=.18f)))))} }

// Blur background dari satu warna (seed Manual / warna Sistem): gradien
// berlapis terang-gelap dari warna itu sendiri, bukan cover lagu.
@Composable fun SeedBlurBg(color:Color){
 val c by animateColorAsState(color,tween(1200,easing=androidx.compose.animation.core.CubicBezierEasing(0.42f,0f,0.58f,1f)),label="seedBlur")//v33:seed pindah halus
 Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
  lerp(c,Color.Black,.25f),lerp(c,Color.Black,.55f)))))
 Box(Modifier.fillMaxSize().background(Brush.radialGradient(
  listOf(lerp(c,Color.White,.30f).copy(alpha=.75f),Color.Transparent),
  center=androidx.compose.ui.geometry.Offset(220f,320f),radius=1050f)))
 Box(Modifier.fillMaxSize().background(Brush.radialGradient(
  listOf(c.copy(alpha=.80f),Color.Transparent),
  center=androidx.compose.ui.geometry.Offset(980f,1500f),radius=1200f)))
 // YumaAmbientCanvas: sheen frosted + dot grid 18dp radius 1.5 alpha .10,
 // hanya di background seed yang sudah ada, tanpa kanvas/fitur baru.
 Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
  Color.White.copy(alpha=.10f),Color.Transparent,Color.Black.copy(alpha=.18f)))))
 Canvas(Modifier.fillMaxSize()){
  val step=18.dp.toPx();val r=1.5.dp.toPx()
  var y=step/2f
  while(y<size.height){var x=step/2f
   while(x<size.width){
    drawCircle(Color.White.copy(alpha=.10f),r,androidx.compose.ui.geometry.Offset(x,y))
    x+=step}
   y+=step}}}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SeekBarSection(s:Song,pos:State<Long>,dur:State<Long>,accent:Color,
 settings:Settings,actions:Actions){
 var scrub by remember(s.id){mutableStateOf<Float?>(null)}
 val posV=pos.value;val durV=dur.value
  val frac=scrub?:if(durV>0)(posV.toFloat()/durV).coerceIn(0f,1f) else 0f
  if(settings.waveOn){
   // SineWaveLine Yuma: stroke 2, amplitudo 8, 2 gelombang, fase jalan;
   // gestur seek yang sudah ada dipertahankan.
   val waveTransition=rememberInfiniteTransition(label="yumaSineWave")
   val phase by waveTransition.animateFloat(0f,(2f*PI).toFloat(),
    infiniteRepeatable(tween(2000,easing=LinearEasing),RepeatMode.Restart),
    label="yumaSinePhase")
   Box(Modifier.fillMaxWidth().height(40.dp).padding(horizontal=24.dp)
    .pointerInput(durV){detectHorizontalDragGestures(
     onDragEnd={scrub?.let{actions.seek((it*durV).toLong())};scrub=null}){change,_->
     change.consume();if(size.width>0)scrub=(change.position.x/size.width).coerceIn(0f,1f)}}
    .pointerInput(durV){detectTapGestures{off->
     if(durV>0)actions.seek((off.x/size.width*durV).toLong())}}){
    Canvas(Modifier.fillMaxSize()){
     val w=size.width;val cy=size.height/2f;val amp=8.dp.toPx()
     fun wavePath():Path=Path().apply{
      val samples=160
      for(i in 0 until samples){
       val x=w*i/(samples-1)
       val y=cy+amp*sin((x/w)*(2f*PI.toFloat()*2f)+phase)
       if(i==0)moveTo(x,y) else lineTo(x,y)}}
     drawPath(wavePath(),Color.White.copy(alpha=.24f),
      style=Stroke(width=2.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
     clipRect(right=w*frac){
      drawPath(wavePath(),accent,
       style=Stroke(width=2.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))}}}
  }else Slider(value=frac,onValueChange={scrub=it},
   onValueChangeFinished={scrub?.let{actions.seek((it*durV).toLong())};scrub=null},
   modifier=Modifier.padding(horizontal=24.dp).height(40.dp),
   thumb={Box(Modifier.size(22.dp).shadow(3.dp,CircleShape).clip(CircleShape)
     .background(accent).border(0.5.dp,Color.Black.copy(alpha=.2f),CircleShape),
     contentAlignment=Alignment.Center){
     Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha=.9f)))}},
   track={st->Box(Modifier.fillMaxWidth().height(8.dp).clip(ShapePill)
    .background(Color.White.copy(alpha=.24f))){
     Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(ShapePill).background(accent))}},
   colors=SliderDefaults.colors(thumbColor=accent,activeTrackColor=accent,
    inactiveTrackColor=Color.White.copy(alpha=.32f)))
  Row(Modifier.fillMaxWidth().padding(horizontal=24.dp)){
   YumaRollingTime(fmt((frac*durV).toLong()))
   Spacer(Modifier.weight(1f))
   YumaRollingTime(fmt(durV))}
}
@OptIn(ExperimentalMaterial3Api::class,ExperimentalFoundationApi::class)
@Composable fun FullPlayer(s:Song,playing:Boolean,pos:State<Long>,dur:State<Long>,accent:Color,
 settings:Settings,onSettings:(Settings)->Unit,actions:Actions,prefs:SharedPreferences,
 sleepEnd:Long,sleepEndOfTrack:Boolean,sa:SongActions,allSongs:List<Song>,
 queue:List<Song>,currentIndex:Int,
 onClose:()->Unit,onQueue:()->Unit,pageState:MutableIntState,sheetProgState:androidx.compose.runtime.MutableFloatState){
 var page by pageState //0 info 1 sampul 2 lirik, ikut tab terakhir
 // Pager 1:1 ala Salt: halaman tetangga ikut gerak mengikuti jari.
 val pagerState=rememberPagerState(initialPage=page.coerceIn(0,2)){3}
 LaunchedEffect(pagerState){snapshotFlow{pagerState.currentPage}.collect{page=it}}
 var coverAngle by remember(s.id){mutableFloatStateOf(0f)}
 var sheetY by remember{mutableFloatStateOf(0f)}
 var queueFrac by remember{mutableFloatStateOf(0f)}
 var dragVel by remember{mutableFloatStateOf(0f)};var lastDragT by remember{mutableLongStateOf(0L)}
 var sheetAnimating by remember{mutableStateOf(false)}
 val fpDensityTop=androidx.compose.ui.platform.LocalDensity.current
 val fpConfig=androidx.compose.ui.platform.LocalConfiguration.current
 val queuePanelHdp=minOf(540f,fpConfig.screenHeightDp*0.62f).dp
 val queuePanelHpx=with(fpDensityTop){queuePanelHdp.toPx()}
 // Tinggi layar dalam px untuk menghitung progres tarik sheet (radius sudut atas).
 val fpScreenHpx=fpConfig.screenHeightDp.toFloat()*fpDensityTop.density
 LaunchedEffect(sheetY){sheetProgState.floatValue=(sheetY/fpScreenHpx.coerceAtLeast(1f)).coerceIn(0f,1f)}
 val sheetScope=rememberCoroutineScope()
 var showSleep by remember{mutableStateOf(false)}
 val act=LocalContext.current as? Activity
 var snapJob by remember{mutableStateOf<Job?>(null)}
 BackHandler{if(queueFrac>0.01f){snapJob?.cancel();snapJob=sheetScope.launch{
   Animatable(queueFrac).animateTo(0f,spring(dampingRatio=0.86f,stiffness=240f)){queueFrac=value}}}
  else onClose()}
 DisposableEffect(settings.keepScreen,settings.immersion){
  if(settings.keepScreen)act?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  if(settings.immersion&&Build.VERSION.SDK_INT>=30)
   act?.window?.insetsController?.hide(android.view.WindowInsets.Type.statusBars())
  onDispose{act?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
   if(Build.VERSION.SDK_INT>=30)act?.window?.insetsController?.show(android.view.WindowInsets.Type.statusBars())}}
 val sens=when(prefs.getString("gesturSensitivitas","Sedang")){"Rendah"->1.5f;"Tinggi"->0.6f;else->1f}
 fun snapSheet(close:Boolean,velocity:Float=0f){snapJob?.cancel();snapJob=sheetScope.launch{
   sheetAnimating=true
   val v=velocity.coerceIn(-6000f,6000f)
   if(close){Animatable(sheetY).animateTo(1100f,spring(dampingRatio=1f,stiffness=250f),initialVelocity=v){sheetY=value};onClose()}
   else Animatable(sheetY).animateTo(0f,spring(dampingRatio=1f,stiffness=250f),initialVelocity=v){sheetY=value}
   sheetAnimating=false}}
 // Panel antrean asli: fraksi ikut jari, lepas spring nerusin velocity jari.
 // Tidak ada hard-stop -460 dan tidak ada dialog yang muncul ngagetin.
 fun snapQueue(open:Boolean){snapJob?.cancel();snapJob=sheetScope.launch{
   Animatable(queueFrac).animateTo(if(open)1f else 0f,
    spring(dampingRatio=0.86f,stiffness=240f),
    initialVelocity=(-dragVel/queuePanelHpx).coerceIn(-3f,3f)){queueFrac=value}}}
 var dragMode by remember{mutableIntStateOf(0)} //0 belum,1 sheet,2 antrean
 // Sumbu tegak dibaca Modifier.draggable, jadi slop bawaan Compose yang
 // memutuskan sumbu; tidak ada lagi ambang 4px buatan. Arah ditentukan sekali
 // dari delta pertama: ke bawah menarik sheet, ke atas membuka antrean.
 val sheetDrag=rememberDraggableState{delta->
  if(dragMode==0)dragMode=if(delta>=0f)1
   else if(prefs.getBoolean("gesturNaikAntrean",true))2 else 1
  if(dragMode==1)sheetY=(sheetY+delta).coerceIn(0f,fpScreenHpx)
  else queueFrac=(queueFrac-delta/queuePanelHpx).coerceIn(0f,1f)}
 // Tab lirik: jari naik, sheet naik dulu baru lirik scroll. Jari turun, lirik
 // scroll ke puncak dulu baru sheet turun. Scroll programatik tidak menarik
 // sheet. Fling diserahkan dengan aturan yang sama.
 val sheetNested=remember{
  object:NestedScrollConnection{
   override fun onPreScroll(available:androidx.compose.ui.geometry.Offset,source:NestedScrollSource):androidx.compose.ui.geometry.Offset{
    if(source!=NestedScrollSource.UserInput)return androidx.compose.ui.geometry.Offset.Zero
    if(queueFrac>0f&&available.y>0f){
     val dy=minOf(available.y,queueFrac*queuePanelHpx)
     queueFrac=(queueFrac-dy/queuePanelHpx).coerceIn(0f,1f)
     return androidx.compose.ui.geometry.Offset(0f,dy)}
    if(sheetY>0f&&available.y<0f){
     val dy=if(sheetY+available.y<0f)-sheetY else available.y
     sheetY=(sheetY+dy).coerceAtLeast(0f)
     return androidx.compose.ui.geometry.Offset(0f,dy)}
    return androidx.compose.ui.geometry.Offset.Zero}
   override fun onPostScroll(consumed:androidx.compose.ui.geometry.Offset,available:androidx.compose.ui.geometry.Offset,source:NestedScrollSource):androidx.compose.ui.geometry.Offset{
    if(source!=NestedScrollSource.UserInput)return androidx.compose.ui.geometry.Offset.Zero
    if(available.y>0f){sheetY+=available.y
     return androidx.compose.ui.geometry.Offset(0f,available.y)}
    if(available.y<0f&&prefs.getBoolean("gesturNaikAntrean",true)){
     queueFrac=(queueFrac-available.y/queuePanelHpx).coerceIn(0f,1f)
     return androidx.compose.ui.geometry.Offset(0f,available.y)}
    return androidx.compose.ui.geometry.Offset.Zero}
   override suspend fun onPreFling(available:Velocity):Velocity{
    if(sheetY>0f){snapSheet(sheetY>fpScreenHpx*0.25f,available.y);return available}
    return Velocity.Zero}
   override suspend fun onPostFling(consumed:Velocity,available:Velocity):Velocity{
    if(queueFrac>0f&&queueFrac<1f){dragVel=available.y;snapQueue(queueFrac>0.32f||available.y<-700f)}
    else if(sheetY>0f)snapSheet(sheetY>fpScreenHpx*0.25f,available.y)
    return Velocity.Zero}}}
 val sheetDragMod=if(settings.gestures)Modifier
  .draggable(state=sheetDrag,orientation=Orientation.Vertical,enabled=true,
   startDragImmediately=sheetAnimating,
   onDragStarted={snapJob?.cancel()},
   onDragStopped={v->
    if(dragMode==2){dragVel=v;snapQueue(queueFrac>0.32f||v<-700f)}
    else snapSheet(sheetY>fpScreenHpx*0.25f,v)
    dragMode=0})
  else Modifier
 // Belakang sheet player transparan (arahan Bos): lagu di belakang kelihatan
 // di pojok atas dan strip bawah, ngga kepotong band/kuping hitam.
 // Celah 10dp di kiri dan kanan dihapus: celah itu memperlihatkan latar
 // aplikasi yang lebih gelap dan kebaca sebagai pita vertikal bertulang
 // tegas di samping lirik. Latar sheet sekarang menyentuh tepi layar kiri
 // dan kanan. Resep latar (Sampul/Dinamis/Polos), Flowing Light, dan teks
 // lirik tidak diubah. Isi sheet ikut melebar 10dp ke tiap sisi (padding
 // horizontal tidak dikembalikan di kolom isi) supaya scrim lirik yang
 // digambar di dalam kolom juga sampai tepi, bukan menyisakan pita baru.
 Box(Modifier.fillMaxSize()){
 // Gelombang/DotGrid sudah pindah ke Background utama aplikasi; nilai lama
 // yang masih tersimpan di prefs jatuh ke Sampul, bukan layar kosong.
 val wallpaper=prefs.getString("wallpaperPemutar","Sampul")!!
  .let{if(it in listOf("Sampul","Dinamis","Polos"))it else "Sampul"}
 // Lapisan latar pemutar: penuh sampai tepi layar, tanpa radius sudut dan
 // tanpa shadow, jadi tidak ada celah atau sudut yang memperlihatkan latar
 // aplikasi. Resep latar Sampul/Dinamis/Polos tidak diubah.
 Box(Modifier.offset{IntOffset(0,sheetY.roundToInt())}.fillMaxSize().graphicsLayer{
val prog=(sheetY/fpScreenHpx.coerceAtLeast(1f)).coerceIn(0f,1f)
val r=with(fpDensityTop){36.dp.toPx()}*prog
val sc=1f-0.18f*prog;scaleX=sc;scaleY=sc
transformOrigin=androidx.compose.ui.graphics.TransformOrigin(0.5f,1f)
shape=RoundedCornerShape(r);clip=r>0.5f}){
Box(Modifier
  // Tarik turun: latar geser apa adanya, tanpa alpha/skala memudar.
  .fillMaxSize()
  // Sudut atas membulat hanya saat sheet ditarik ke bawah: radius tumbuh
  // mengikuti jarak tarik (0 saat diam, maksimal 36dp saat sheet penuh turun),
  // jadi sudut atas tidak terlihat sebagai kotak kaku. Sudut bawah tidak
  // dibulatkan karena sheet menembus tepi bawah layar.
  // Dasar selalu opak supaya daftar di belakang tidak tembus ke player.
  // Untuk Sampul dasarnya diambil dari aksen sampul yang digelapkan
  // (darkMuted), bukan #141517 rata, supaya warna cover tetap terasa.
  // Dua cabang ini harus sama-sama Brush: kalau satu Brush satu Color,
  // tipe gabungannya Any dan Modifier.background tidak punya kandidat.
  .background(if(wallpaper=="Sampul")
   Brush.verticalGradient(listOf(darkMuted(accent),Color(0xFF0A0B0D)))
   else SolidColor(Color(0xFF141517)))
  .background(if(wallpaper=="Polos")lerp(Color(0xFF141517),accent,0.12f) else Color.Transparent)
  // Glow aksen di belakang sampul: kecil untuk Polos, paling terasa di Sampul.
  .background(Brush.radialGradient(listOf(accent.copy(alpha=when(wallpaper){
   "Polos"->.06f;"Dinamis"->.16f;else->.18f}),Color.Transparent),radius=900f))
  ){
  when(wallpaper){
   // Dinamis = Flowing Light gelap mengalir mengikuti warna cover.
   "Dinamis"->FlowingLightBg(s,playing)
   // Sampul = background dari cover album (blur, lebih terang),
   // sampul albumnya sendiri tetap kotak rounded tidak berputar.
   "Sampul"->{
    // Ambient ala Salt: cover diperkecil dulu (256) baru diblur 24dp, jadi
    // warnanya tetap pekat dan tidak "banding" seperti bitmap 1024 + blur 34.
    // Drift 34 detik bikin latar terasa hidup tanpa menarik perhatian.
    val drift by rememberInfiniteTransition(label="ambientDrift").animateFloat(
     initialValue=0f,targetValue=1f,
     animationSpec=infiniteRepeatable(tween(34000,easing=LinearEasing),RepeatMode.Reverse),
     label="ambientDriftValue")
    Crossfade(targetState=s,animationSpec=tween(600),label="ambientBg"){song->
     Cover(song,Modifier.fillMaxSize().graphicsLayer{
      val k=1.14f+drift*.04f
      scaleX=k;scaleY=k
      translationX=(drift-.5f)*26f
      translationY=(drift-.5f)*-20f}.blur(24.dp),0.dp,true,256)}
    // Vignette radial: tengah bersih, tepi gelap. Menggantikan overlay hitam
    // rata .30/.24/.46 yang bikin cover jadi abu kecoklatan.
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(
     0f to Color.Transparent,0.55f to Color.Transparent,
     1f to Color.Black.copy(alpha=.45f))))
    // Scrim tipis di bawah saja, buat kontras tombol dan progres.
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
     listOf(Color.Transparent,Color.Transparent,Color.Black.copy(alpha=.34f)))))}
   // Polos = background gelap rata, tanpa glow dan tanpa piringan.
   else->{}
  }
 // Isi pemutar tetap di posisi lama (inset safe area atas/kiri/kanan dan
 // padding vertikal 10dp), jadi play, prev, next, sampul, judul, progres,
 // dan baris tombol bawah tidak bergeser.
 }
Box(Modifier.fillMaxSize()
  // Isi ikut ter-clip radius yang sama dengan lapisan latar, jadi sudut atas
  // membulat terlihat utuh dan tidak ada isi yang menonjol di luar sudut.
  .windowInsetsPadding(WindowInsets.safeDrawing.only(
   WindowInsetsSides.Top+WindowInsetsSides.Start+WindowInsetsSides.End)).padding(vertical=10.dp)){
 Column(Modifier.fillMaxSize().padding(bottom=10.dp),horizontalAlignment=Alignment.CenterHorizontally){
  Row(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=0.dp).padding(top=18.dp)
   .then(sheetDragMod),
   verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
   Column(Modifier.fillMaxWidth()
    .padding(horizontal=10.dp,vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally){
    // Marquee: lebar seperlunya (judul pendek tetap di tengah oleh
    // Column), teks rata kiri di dalam marquee biar salinan judul
    // panjang tidak tumpang tindih kayak textAlign Center.
    Text(if(settings.showFileName)File(s.path).name else s.title,fontWeight=FontWeight.ExtraBold,
     style=MaterialTheme.typography.headlineLarge,lineHeight=30.sp,color=Color.White,maxLines=1,
     overflow=TextOverflow.Clip,
     modifier=Modifier.widthIn(max=440.dp).height(34.dp).padding(top=2.dp)
      .basicMarquee(iterations=Int.MAX_VALUE,initialDelayMillis=900,repeatDelayMillis=1400,velocity=30.dp))
    Text(s.artist,color=Color.White.copy(alpha=.75f),style=MaterialTheme.typography.bodyMedium,lineHeight=18.sp,
     fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis,
     textAlign=androidx.compose.ui.text.style.TextAlign.Center,
     modifier=Modifier.fillMaxWidth().clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){sa.goArtist(s)})}}
  Box(Modifier.weight(1f).fillMaxWidth()
   .clipToBounds()
   // Gestur sheet di area halaman: tombol dan slider di bawah tidak kena
   // karena gestur ini tidak dipasang di sana. Daftar lirik tetap menang
   // untuk scroll-nya, sisanya diteruskan ke sheet lewat nested scroll.
   .then(sheetDragMod)
   .nestedScroll(sheetNested),
   contentAlignment=Alignment.Center){
   // Halaman lirik digambar selebar panel: scrim-nya jadi menyentuh tepi
   // kiri dan kanan, tidak ada pita 24dp yang lebih terang di sisinya.
   // Halaman lain tetap memakai padding 24dp, dan teks lirik tetap 24dp
   // dari tepi lewat contentPadding LazyColumn.
   HorizontalPager(state=pagerState,
 flingBehavior=PagerDefaults.flingBehavior(state=pagerState,
  snapAnimationSpec=spring(stiffness=Spring.StiffnessMediumLow)),
    userScrollEnabled=settings.gestures&&prefs.getBoolean("gesturGeserHalaman",true),
    modifier=Modifier.fillMaxSize()){pg->
   Box(Modifier.fillMaxSize().then(
    if(pg==2&&settings.lyricsOn)Modifier else Modifier.padding(horizontal=24.dp)),
    contentAlignment=Alignment.Center){
   when(pg){
    0->Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
     verticalArrangement=Arrangement.spacedBy(12.dp)){
     Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
      InfoToggle(Icons.Outlined.LightMode,"Pertahankan Layar Tetap Aktif",settings.keepScreen,accent,
       Modifier.weight(1f)){onSettings(settings.copy(keepScreen=it))}
      InfoToggle(Icons.Outlined.Fullscreen,"Mode Imersi",settings.immersion,accent,
       Modifier.weight(1f)){onSettings(settings.copy(immersion=it))}}
     Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
      InfoToggle(Icons.Outlined.GraphicEq,"Original Sound",settings.bitPerfect,accent,
       Modifier.weight(1f)){onSettings(settings.copy(bitPerfect=it))}
      InfoToggle(Icons.Outlined.Lyrics,"Lirik",settings.lyricsOn,accent,
       Modifier.weight(1f)){onSettings(settings.copy(lyricsOn=it))}}
     InfoCard{
      Text("Informasi Audio",fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleMedium,color=Color.White,
       modifier=Modifier.padding(top=10.dp))
      Text("Direct Output Mode",style=MaterialTheme.typography.bodySmall,
       color=Color.White.copy(alpha=.55f))
      listOf("Format" to "${extOf(s).uppercase()} · ${qualityOf(s)}",
       "Bitrate ±" to "${bitrateKbps(s)} kbps","Ukuran" to fmtSize(s.size),
       "Durasi" to fmt(s.duration)).forEach{(k,v)->
       Row(Modifier.padding(vertical=5.dp)){
        Text(k,Modifier.width(90.dp),color=Color.White.copy(alpha=.55f),style=MaterialTheme.typography.bodyMedium)
        Text(v,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.bodyMedium,color=Color.White)}}
      Spacer(Modifier.height(8.dp))}
     InfoCard{
      Text("Dari Album",fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleMedium,color=Color.White,
       modifier=Modifier.padding(top=10.dp,bottom=6.dp))
      Row(Modifier.fillMaxWidth().noRippleClick{sa.goAlbum(s)}.padding(bottom=12.dp),
       verticalAlignment=Alignment.CenterVertically){
       CoverSize(s,52.dp,12.dp,true);Spacer(Modifier.width(12.dp))
       Column{Text(s.album,fontWeight=FontWeight.Bold,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(s.artist,style=MaterialTheme.typography.bodySmall,color=Color.White.copy(alpha=.55f))}}}
     InfoCard{
      Text("Artis yang Berpartisipasi",fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleMedium,color=Color.White,
       modifier=Modifier.padding(top=10.dp,bottom=6.dp))
      Row(Modifier.fillMaxWidth().clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){sa.goArtist(s)}.padding(bottom=12.dp),
       verticalAlignment=Alignment.CenterVertically){
       Cover(s,Modifier.size(52.dp),26.dp,true);Spacer(Modifier.width(12.dp))
       Column{Text(s.artist,fontWeight=FontWeight.Bold,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text("${allSongs.count{it.artist==s.artist}} Lagu",style=MaterialTheme.typography.bodySmall,
         color=Color.White.copy(alpha=.55f))}}}}
    2->if(settings.lyricsOn)LyricsPanel(s,pos,accent,actions)
       else Text("Lirik belum tersedia untuk lagu ini.",color=Color.White.copy(alpha=.75f),
   modifier=Modifier.clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha=.24f))
    .border(0.5.dp,Color.White.copy(alpha=.14f),RoundedCornerShape(24.dp))
    .padding(horizontal=24.dp,vertical=24.dp),
   textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    else->{
     // Piringan berputar hanya kalau Gaya Pemutar = Lingkaran; nilai
     // lama "Piringan" tidak lagi membocorkan piringan ke mode lain.
     val round=prefs.getString("gayaPemutar","Bawaan")=="Lingkaran"
     val spinOn=prefs.getBoolean("spin",true)
     LaunchedEffect(playing,round,spinOn,pagerState.isScrollInProgress,sheetY){
      while(playing&&round&&spinOn&&!pagerState.isScrollInProgress&&sheetY==0f){
       coverAngle=(coverAngle+0.4f)%360f;delay(16)}}
     BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
      val coverSize=minOf(368.dp,maxWidth*0.92f,maxHeight*0.94f)
     Box(Modifier.size(coverSize)
      .pointerInput(s.id){detectTapGestures(onDoubleTap={
       if(prefs.getBoolean("gesturKetukDua",true))actions.toggle()})}){
      Box(Modifier.fillMaxSize().clip(if(round)CircleShape else ShapeSheet).background(
       Brush.radialGradient(listOf(Color.White.copy(alpha=.14f),Color.Transparent),radius=600f)))
      if(round)Box(Modifier.fillMaxSize().padding(10.dp).rotate(coverAngle)){
       Cover(s,Modifier.fillMaxSize().shadow(28.dp,DiscHoleShape).clip(DiscHoleShape),999.dp,true,1024)}
      else Cover(s,Modifier.fillMaxSize().shadow(28.dp,ShapeSheet),28.dp,true,1024)
      if(round)Image(painterResource(R.drawable.cd_overlay),null,Modifier.fillMaxSize())
     }
     }
     }
   }
   }
   }
  }
  Row(Modifier.padding(top=2.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),
   verticalAlignment=Alignment.CenterVertically){
   (0..2).forEach{pg->
    Box(Modifier.width(26.dp).height(22.dp).noRippleClick{sheetScope.launch{pagerState.animateScrollToPage(pg)}},contentAlignment=Alignment.Center){
     val dotW by animateDpAsState(if(page==pg)18.dp else 7.dp,tween(380,easing=FastOutSlowInEasing),label="dot")
     Box(Modifier.width(dotW).height(7.dp).clip(ShapePill)
      .background(if(page==pg)accent else Color.White.copy(alpha=.3f)))}}}
  if(page!=2)Column(Modifier.padding(start=32.dp,end=32.dp,top=6.dp,bottom=2.dp),
   horizontalAlignment=Alignment.CenterHorizontally){
   MiniLyricLine(s,pos,accent)}
  SeekBarSection(s,pos,dur,accent,settings,actions)
  Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically,
   horizontalArrangement=Arrangement.Center){
   IconButton(onClick=actions.prev,modifier=Modifier.size(56.dp)){
    Icon(Icons.Outlined.SkipPrevious,"Lagu sebelumnya",Modifier.size(30.dp),tint=Color.White)}
   Spacer(Modifier.width(30.dp))
   Box(Modifier.size(68.dp).clip(CircleShape).background(accent,CircleShape)
    .border(0.8.dp,Brush.verticalGradient(listOf(
      Color.White.copy(alpha=.45f),Color.White.copy(alpha=.10f))),CircleShape)
    .noRippleClick(label=if(playing)"Jeda" else "Putar"){actions.toggle()},
    contentAlignment=Alignment.Center){
    Icon(if(playing)Icons.Outlined.Pause else Icons.Outlined.PlayArrow,null,
     tint=if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White,modifier=Modifier.size(42.dp))}
   Spacer(Modifier.width(30.dp))
   IconButton(onClick=actions.next,modifier=Modifier.size(56.dp)){
    Icon(Icons.Outlined.SkipNext,"Lagu berikutnya",Modifier.size(30.dp),tint=Color.White)}}
  Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=6.dp),
   verticalAlignment=Alignment.CenterVertically){
   Box(Modifier.weight(1f),contentAlignment=Alignment.Center){
    Box(Modifier.size(48.dp).noRippleClick(label="Ulangi"){onSettings(settings.copy(repeat=when(settings.repeat){0->2;2->1;else->0}))},contentAlignment=Alignment.Center){Icon(if(settings.repeat==1)Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,null,tint=if(settings.repeat>0)accent else Color.White,modifier=Modifier.size(22.dp))}}
   Box(Modifier.weight(1f),contentAlignment=Alignment.Center){
    Box(Modifier.size(48.dp).noRippleClick(label="Timer tidur"){showSleep=true},contentAlignment=Alignment.Center){Icon(Icons.Outlined.Timer,null,tint=if(sleepEnd>0||sleepEndOfTrack)accent else Color.White,modifier=Modifier.size(22.dp))}
    if(sleepEnd>0)Box(Modifier.align(Alignment.TopEnd).padding(end=18.dp,top=2.dp)
     .clip(ShapePill).background(accent).padding(horizontal=6.dp,vertical=1.dp)){
     Text("${((sleepEnd-System.currentTimeMillis())/60000).coerceAtLeast(1)}",
      style=MaterialTheme.typography.labelSmall,fontWeight=FontWeight.ExtraBold,
      color=if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White)}}
   Box(Modifier.weight(1f),contentAlignment=Alignment.Center){
    Box(Modifier.size(48.dp).noRippleClick(label="Gelombang audio"){onSettings(settings.copy(waveOn=!settings.waveOn))},contentAlignment=Alignment.Center){Icon(Icons.Outlined.GraphicEq,null,tint=if(settings.waveOn)accent else Color.White,modifier=Modifier.size(22.dp))}}
   Box(Modifier.weight(1f),contentAlignment=Alignment.Center){PlayerMenu(s,sa,settings)}}
  Spacer(Modifier.height(6.dp))
 }
 }
 }
 // Panel antrean asli naik dari bawah ngikut queueFrac: isi daftar lagu
 // langsung kelihatan saat ditarik, bukan kotak kosong lalu dialog ngagetin.
 if(queueFrac>0.001f){
  Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=0.38f*queueFrac))
   .noRippleClick{snapQueue(false)})
  val qState=rememberLazyListState()
  val pqReorder=rememberReorderableLazyListState(qState){from,to->
   val fi=queueIndexOfKey(queue,from.key);val ti=queueIndexOfKey(queue,to.key)
   if(fi>=0&&ti>=0&&fi!=ti)actions.queueMove(fi,ti)}
  LaunchedEffect(queueFrac>0.9f,currentIndex){
   if(queueFrac>0.9f&&currentIndex in queue.indices)qState.scrollToItem(currentIndex)}
  val qHeaderDrag=Modifier.pointerInput(Unit){detectVerticalDragGestures(
   onDragStart={snapJob?.cancel();dragVel=0f;lastDragT=0L},
   onDragEnd={snapQueue(!(queueFrac<0.68f||dragVel>700f))},
   onDragCancel={snapQueue(true)}){change,d->
   change.consume()
   val now=System.currentTimeMillis()
   if(lastDragT>0L&&now>lastDragT)
    dragVel=dragVel*0.7f+(d*1000f/(now-lastDragT))*0.3f
   lastDragT=now
   queueFrac=(queueFrac-d/queuePanelHpx).coerceIn(0f,1f)}}
  Column(Modifier.align(Alignment.BottomCenter)
   .offset{IntOffset(0,((1f-queueFrac)*queuePanelHpx).roundToInt())}
   .padding(start=PanelMargin,end=PanelMargin,bottom=PanelMargin)
   .widthIn(max=520.dp).fillMaxWidth().height(queuePanelHdp)
   .shadow(24.dp,ShapeSheet)
   .clip(ShapeSheet)
   .panelBg(ShapeSheet)
   .padding(horizontal=PanelPad)){
   Box(Modifier.align(Alignment.CenterHorizontally).then(qHeaderDrag)
    .padding(top=10.dp,bottom=6.dp).width(42.dp).height(5.dp)
    .clip(ShapePill)
    .background(MaterialTheme.colorScheme.surfaceContainer))
   Row(Modifier.fillMaxWidth().then(qHeaderDrag)
    .padding(start=6.dp,end=2.dp,bottom=6.dp),
    verticalAlignment=Alignment.CenterVertically){
    Text("Antrean putar",fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleMedium,
     modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
    Text("${queue.size} lagu",style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.SemiBold,
     color=MaterialTheme.colorScheme.onSurfaceVariant)}
   if(queue.isEmpty())Text("Antrean kosong",Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=24.dp),
    color=MaterialTheme.colorScheme.onSurfaceVariant)
   LazyColumn(state=qState,modifier=Modifier.weight(1f).fillMaxWidth()
     .yumaFadingEdge(scrolled=rememberListScrolled(qState)),
    contentPadding=PaddingValues(top=8.dp,bottom=10.dp)){
    itemsIndexed(queue,key={i,song->queueKey(queue,i)}){i,song->
     var qMenu by remember(song.id){mutableStateOf(false)}
     var qEdit by remember(song.id){mutableStateOf(false)}
     ReorderableItem(pqReorder,key=queueKey(queue,i)){_ ->
     val h=LocalYumaHaptics.current
     Box{
     Row(Modifier.fillMaxWidth()
      .noRippleClick(onLongClick={qMenu=true}){if(i==currentIndex)actions.toggle() else actions.queuePlay(i)}
      .heightIn(min=64.dp).padding(horizontal=8.dp,vertical=8.dp),
      verticalAlignment=Alignment.CenterVertically){
      CoverSize(song,48.dp,12.dp,true);Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)){
       Text(song.title,color=if(i==currentIndex)accent else MaterialTheme.colorScheme.onSurface,
        fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleSmall,lineHeight=18.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
       Text("${song.artist} · ${song.album}",style=MaterialTheme.typography.bodySmall,lineHeight=17.5.sp,
        color=MaterialTheme.colorScheme.onSurfaceVariant)}
      Column(horizontalAlignment=Alignment.End){
       Text(fmt(song.duration),style=MaterialTheme.typography.labelMedium,
        color=MaterialTheme.colorScheme.onSurfaceVariant)}
      DragHandleCell(Modifier.draggableHandle(
       onDragStarted={h.longPress()},onDragStopped={h.segmentTick()}))}
     if(qMenu)SongMenuSheet(song,sa.copy(removeFromPlaylist={actions.queueRemove(i)}),settings,
      {onSettings(it)},{},removeLabel="Hapus dari Antrean",
      onEditTag={qMenu=false;qEdit=true},onClose={qMenu=false})
     if(qEdit)EditMetadataSheet(song){qEdit=false}
     }}}}
   Spacer(Modifier.navigationBarsPadding().height(8.dp))}}
}
 if(showSleep)FloatSheet("Timer Tidur",{showSleep=false},showClose=false){
  SleepChoices(sleepEnd,sleepEndOfTrack,actions){showSleep=false}}
}
@Composable fun InfoCard(content:@Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
  .glassBg(RoundedCornerShape(18.dp),useHaze=false,solid=true)
  .padding(horizontal=16.dp,vertical=12.dp),content=content)}
@Composable fun InfoToggle(icon:androidx.compose.ui.graphics.vector.ImageVector,label:String,
 value:Boolean,accent:Color,modifier:Modifier,onChange:(Boolean)->Unit){
 Row(modifier.heightIn(min=62.dp).clip(RoundedCornerShape(18.dp))
  .background(if(value)accent else lerp(Color(0xFF18181B),accent,0.28f).copy(alpha=.72f))
  .border(0.5.dp,Color.White.copy(alpha=.14f),RoundedCornerShape(18.dp))
  .noRippleClick{onChange(!value)}.padding(horizontal=18.dp,vertical=12.dp),
  verticalAlignment=Alignment.CenterVertically){
  Icon(icon,null,tint=if(value)(if(accent.luminance()>0.45f)Color(0xFF17181A) else Color.White) else Color.White,
   modifier=Modifier.size(23.dp))
  Spacer(Modifier.width(10.dp))
  Text(label,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Bold,lineHeight=16.sp,
   color=if(value)(if(accent.luminance()>0.45f)Color(0xFF17181A) else Color.White) else Color.White,
   maxLines=2,overflow=TextOverflow.Ellipsis)}}
// Deteksi encoding lirik berlapis: BOM UTF-16 LE/BE, BOM UTF-8, UTF-16
// tanpa BOM, lalu UTF-8 ketat. Kalau bukan UTF-8, byte diperiksa: banyak
// byte tinggi = GB18030 (berkas lama), kalau tidak = Windows-1252, dan
// ISO-8859-1 sebagai lapis terakhir yang selalu berhasil.
fun decodeLyricBytes(bytes:ByteArray):String{
 if(bytes.isEmpty())return ""
 if(bytes.size>=2&&bytes[0]==0xFF.toByte()&&bytes[1]==0xFE.toByte())
  return String(bytes,2,bytes.size-2,Charsets.UTF_16LE)
 if(bytes.size>=2&&bytes[0]==0xFE.toByte()&&bytes[1]==0xFF.toByte())
  return String(bytes,2,bytes.size-2,Charsets.UTF_16BE)
 val off=if(bytes.size>=3&&bytes[0]==0xEF.toByte()&&bytes[1]==0xBB.toByte()&&
  bytes[2]==0xBF.toByte())3 else 0
 if(bytes.size>20){var nul=0;var n=0;var i=1
  while(i<minOf(bytes.size,2000)){if(bytes[i]==0.toByte())nul++;n++;i+=2}
  if(n>0&&nul>n*3/4)return String(bytes,Charsets.UTF_16LE)}
 fun strict(cs:java.nio.charset.Charset):String?=try{cs.newDecoder()
   .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
   .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
   .decode(java.nio.ByteBuffer.wrap(bytes,off,bytes.size-off)).toString()}
  catch(e:Exception){null}
 strict(Charsets.UTF_8)?.let{return it}
 var high=0;var i=off
 while(i<bytes.size){if((bytes[i].toInt() and 0xFF)>=0x80)high++;i++}
 val cs=when{
  high==0->Charsets.UTF_8
  high*5L>=bytes.size.toLong()*2->java.nio.charset.Charset.forName("GB18030")
  else->java.nio.charset.Charset.forName("windows-1252")}
 return try{String(bytes,off,bytes.size-off,cs)}catch(e:Exception){
  String(bytes,off,bytes.size-off,Charsets.ISO_8859_1)}
}
// Mojibake khas UTF-8 yang terbaca sebagai Latin-1/1252 (Ã©, â€œ, ï»¿):
// byte dikembalikan lewat ISO-8859-1 lalu dibaca ulang sebagai UTF-8.
// Dipakai untuk lirik embedded yang sudah berbentuk String dari tag.
fun repairMojibake(raw:String):String{
 if(raw.isEmpty())return raw
 fun bad(t:String)=t.count{it=='Ã'||it=='Â'||it=='ð'||it=='\uFFFD'}
 val before=bad(raw)
 if(before==0)return raw
 val back=try{String(raw.toByteArray(Charsets.ISO_8859_1),Charsets.UTF_8)}
  catch(e:Exception){return raw}
 return if(bad(back)<before)back else raw}
fun embeddedLyrics(ctx:Context,s:Song):String?{
 // Baca tag utuh lewat library metadata dulu: atom moov M4A sering di ekor
 // file (file 15MB, (c)lyr lewat dari 12MB pertama yang dibaca parser manual
 // di bawah, makanya lirik lagu Amazon tidak kebaca). Parser manual tetap
 // jadi cadangan buat SYLT dan format lain.
 try{val f=File(s.path)
  if(f.isFile){
   val tag=when(extOf(s)){
    "m4a","mp4"->org.jaudiotagger.audio.mp4.Mp4TagReader().read(f.toPath())
    "mp3","flac"->org.jaudiotagger.audio.AudioFileIO.read(f).tag
    else->null}
   val txt=tag?.getFirst(org.jaudiotagger.tag.FieldKey.LYRICS)
   if(!txt.isNullOrBlank())return txt}}catch(e:Exception){}
 try{
  val bytes=ctx.contentResolver.openInputStream(s.uri)?.use{val buf=ByteArray(12_000_000)
   var n=0;while(n<buf.size){val r=it.read(buf,n,buf.size-n);if(r<0)break;n+=r}
   buf.copyOf(n)}?:return null
  fun cs(enc:Int)=when(enc){1->Charsets.UTF_16;2->Charsets.UTF_16BE
   3->Charsets.UTF_8;else->Charsets.ISO_8859_1}
  fun afterDesc(j0:Int,end:Int,enc:Int):Int{var j=j0
   if(enc==1||enc==2){while(j+1<end&&!(bytes[j]==0.toByte()&&bytes[j+1]==0.toByte()))j+=2
    return minOf(end,j+2)}
   while(j<end&&bytes[j]!=0.toByte())j++;return minOf(end,j+1)}
  // ID3v2.2/2.3/2.4 (MP3, WAV/AIFF chunk id3): USLT, SYLT, TXXX lirik
  var id3=-1;var scan=0
  while(scan+10<bytes.size&&scan<1_000_000){
   if(bytes[scan]==0x49.toByte()&&bytes[scan+1]==0x44.toByte()&&
    bytes[scan+2]==0x33.toByte()&&bytes[scan+3].toInt() in 2..4){id3=scan;break}
   scan++}
  if(id3>=0){
   val ver=bytes[id3+3].toInt();val flags=bytes[id3+5].toInt() and 0xff
   val tagSize=((bytes[id3+6].toInt()and 0x7f)shl 21)or((bytes[id3+7].toInt()and 0x7f)shl 14)or
    ((bytes[id3+8].toInt()and 0x7f)shl 7)or(bytes[id3+9].toInt()and 0x7f)
   val end=minOf(bytes.size,id3+10+tagSize);var i=id3+10
   if(flags and 0x40!=0&&ver>=3&&i+4<=end){
    val eh=if(ver==4)((bytes[i].toInt()and 0x7f)shl 21)or((bytes[i+1].toInt()and 0x7f)shl 14)or
      ((bytes[i+2].toInt()and 0x7f)shl 7)or(bytes[i+3].toInt()and 0x7f)
     else 4+(((bytes[i].toInt()and 0xff)shl 24)or((bytes[i+1].toInt()and 0xff)shl 16)or
      ((bytes[i+2].toInt()and 0xff)shl 8)or(bytes[i+3].toInt()and 0xff))
    i+=eh}
   val hdr=if(ver==2)6 else 10
   var sylt:String?=null
   while(i+hdr<=end){
    val id=if(ver==2)String(bytes,i,3,Charsets.ISO_8859_1)
     else String(bytes,i,4,Charsets.ISO_8859_1)
    if(id[0].code==0||id.any{it.code<32})break
    val sz=when(ver){2->((bytes[i+3].toInt()and 0xff)shl 16)or
       ((bytes[i+4].toInt()and 0xff)shl 8)or(bytes[i+5].toInt()and 0xff)
     4->((bytes[i+4].toInt()and 0x7f)shl 21)or((bytes[i+5].toInt()and 0x7f)shl 14)or
       ((bytes[i+6].toInt()and 0x7f)shl 7)or(bytes[i+7].toInt()and 0x7f)
     else->((bytes[i+4].toInt()and 0xff)shl 24)or((bytes[i+5].toInt()and 0xff)shl 16)or
       ((bytes[i+6].toInt()and 0xff)shl 8)or(bytes[i+7].toInt()and 0xff)}
    if(sz<=0||i+hdr+sz>end)break
    val f=i+hdr;val fe=f+sz
    if((id=="USLT"||id=="ULT")&&sz>4){
     val enc=bytes[f].toInt();val j=afterDesc(f+4,fe,enc)
     if(j<fe){val txt=String(bytes,j,fe-j,cs(enc)).trim{it.code==0||it==' '||it=='\n'||it=='\r'}
      if(txt.isNotBlank())return txt}}
    if((id=="SYLT"||id=="SLT")&&sz>6){
     val enc=bytes[f].toInt();val fmt=bytes[f+4].toInt()
     var j=afterDesc(f+6,fe,enc);val sb=StringBuilder()
     while(j<fe){val e=afterDesc(j,fe,enc)
      val txt=String(bytes,j,maxOf(0,e-j-if(enc==1||enc==2)2 else 1),cs(enc)).trim()
      if(e+4>fe)break
      val ts=((bytes[e].toInt()and 0xff)shl 24)or((bytes[e+1].toInt()and 0xff)shl 16)or
       ((bytes[e+2].toInt()and 0xff)shl 8)or(bytes[e+3].toInt()and 0xff)
      if(txt.isNotBlank()){val ms=if(fmt==2)ts.toLong() else ts.toLong()*10
       sb.append("[%02d:%02d.%02d]".format(ms/60000,ms%60000/1000,ms%1000/10))
        .append(txt).append('\n')}
      j=e+4}
     if(sb.isNotBlank())sylt=sb.toString()}
    if(id=="TXXX"&&sz>1){
     val enc=bytes[f].toInt();val j=afterDesc(f+1,fe,enc)
     val desc=String(bytes,f+1,maxOf(0,j-f-1-if(enc==1||enc==2)2 else 1),cs(enc))
     if(desc.contains("lyric",true)&&j<fe){
      val txt=String(bytes,j,fe-j,cs(enc)).trim{it.code==0||it==' '||it=='\n'||it=='\r'}
      if(txt.isNotBlank())return txt}}
    i+=hdr+sz}
   if(sylt!=null)return sylt}
  // MP4/M4A atom (c)lyr -> data
  var m=0
  while(m+16<bytes.size){
   if(bytes[m]==0xA9.toByte()&&bytes[m+1]=='l'.code.toByte()&&
    bytes[m+2]=='y'.code.toByte()&&bytes[m+3]=='r'.code.toByte()){
    var d=m+4;val limit=minOf(bytes.size,m+64)
    while(d+16<limit){if(String(bytes,d,4,Charsets.ISO_8859_1)=="data"){
      val sz=((bytes[d-4].toInt()and 0xff)shl 24)or((bytes[d-3].toInt()and 0xff)shl 16)or
       ((bytes[d-2].toInt()and 0xff)shl 8)or(bytes[d-1].toInt()and 0xff)
      val type=((bytes[d+4].toInt()and 0xff)shl 24)or((bytes[d+5].toInt()and 0xff)shl 16)or
       ((bytes[d+6].toInt()and 0xff)shl 8)or(bytes[d+7].toInt()and 0xff)
      val from=d+16;val to=if(sz>16)minOf(bytes.size,d-4+sz) else bytes.size
      if(from<to){val txt=if(type==2)String(bytes,from,to-from,Charsets.UTF_16)
        else decodeLyricBytes(bytes.copyOfRange(from,to))
       if(txt.isNotBlank())return txt.trim{it.code==0||it==' '||it=='\n'||it=='\r'}};break}
     d++}
    break}
   m++}
  // Vorbis comment FLAC/OGG/Opus: entri length-prefixed, nilai UTF-8 asli
  val head=String(bytes,0,minOf(bytes.size,4_000_000),Charsets.ISO_8859_1)
  for(key in listOf("LYRICS=","UNSYNCEDLYRICS=","SYNCEDLYRICS=","LYRIC=")){
   var from=0
   while(true){val idx=head.indexOf(key,from,true);if(idx<0)break
    if(idx>=4){val len=(bytes[idx-4].toInt()and 0xff)or
       ((bytes[idx-3].toInt()and 0xff)shl 8)or((bytes[idx-2].toInt()and 0xff)shl 16)or
       ((bytes[idx-1].toInt()and 0xff)shl 24)
     val vlen=len-key.length
     if(vlen>0&&idx+key.length+vlen<=bytes.size){
      val txt=decodeLyricBytes(bytes.copyOfRange(idx+key.length,idx+key.length+vlen))
      if(txt.isNotBlank())return txt.trim{it.code==0||it==' '||it=='\n'||it=='\r'}}}
    from=idx+key.length}}
  val lm=Regex("(?i)(?:UNSYNCED)?LYRICS=").find(head)
  if(lm!=null){var tx=head.substring(lm.range.last+1)
   val cut=tx.indexOfFirst{it.code==0};if(cut>0)tx=tx.substring(0,cut)
   if(tx.isNotBlank()&&tx.any{it=='\n'})return tx.trim()}
 }catch(e:Exception){}
 return null
}
object LyricCache{
 private val map=object:LinkedHashMap<Long,LyricDoc>(32,0.75f,true){
  override fun removeEldestEntry(e:MutableMap.MutableEntry<Long,LyricDoc>?)=size>24}
 @Synchronized fun get(id:Long):LyricDoc?=map[id]
 @Synchronized fun put(id:Long,doc:LyricDoc){map[id]=doc}
 @Synchronized fun remove(id:Long){map.remove(id)}
}
// Spinner lirik kosong dibuang (arahan Bos): tidak ada lagi scan folder fuzzy
// + query MediaStore per ekstensi yang bikin lagu tanpa lirik muter 1-2 detik.
// Jalur lirik sekarang cuma file nama persis di samping lagu + embedded, dan
// hasilnya (termasuk kosong) dicatat permanen per lagu, jadi buka berikutnya
// dan habis restart langsung tampil tanpa muter. Kunci cache ikut ukuran +
// waktu ubah file, habis Edit Metadata otomatis kehitung ulang. File lirik
// nama persis yang baru ditambah tetap ketemu walau cache kosong tercatat.
fun exactLyricFiles(s:Song):List<Pair<File,String>>{
 val dir=File(s.path).parentFile;val base=File(s.path).nameWithoutExtension
 val dirs=listOfNotNull(dir,dir?.let{File(it,"Lyrics")},dir?.let{File(it,"lyrics")},
  dir?.parentFile?.let{File(it,"Lyrics")})
 val wanted=listOf(base,s.title,"${s.artist} - ${s.title}","${s.title} - ${s.artist}",
  "${s.artist}-${s.title}")
 val out=mutableListOf<Pair<File,String>>()
 for(ext in listOf("spl","lrc","ttml","ass","ssa","srt","vtt","xml","txt","lyr"))
  for(d in dirs)for(name in wanted){
   val f=File(d,"$name.$ext");if(f.isFile)out+=f to ext}
 return out}
// Versi 2: decoder encoding diganti, cache lama (yang bisa berisi
// mojibake) tidak boleh dipakai lagi.
fun lyricCacheKey(s:Song):String=
 "v2_${s.id}_${s.size}_${File(s.path).lastModified()}_${s.path.hashCode()}"
fun loadLyricDocCached(ctx:Context,s:Song):LyricDoc{
 LyricCache.get(s.id)?.let{return it}
 val prefs=ctx.getSharedPreferences("lyric_cache",Context.MODE_PRIVATE)
 val key=lyricCacheKey(s)
 prefs.getString(key,null)?.let{raw->
  try{val o=org.json.JSONObject(raw);val arr=o.getJSONArray("lines")
   val lines=(0 until arr.length()).map{i->val a=arr.getJSONArray(i)
    val wa=a.getJSONArray(2)
    LyricLine(a.getLong(0),a.getString(1),(0 until wa.length()).map{j->
     val w=wa.getJSONArray(j);LyricWord(w.getLong(0),w.getString(1),w.getBoolean(2))})}
   val doc=LyricDoc(lines,o.optString("src"))
   if(doc.lines.isNotEmpty()||exactLyricFiles(s).isEmpty()){
    LyricCache.put(s.id,doc);return doc}
  }catch(e:Exception){}}
 val doc=loadLyricDoc(ctx,s);LyricCache.put(s.id,doc)
 try{val arr=org.json.JSONArray()
  doc.lines.forEach{line->val wa=org.json.JSONArray()
   line.words.forEach{w->wa.put(org.json.JSONArray().put(w.time).put(w.text).put(w.spaceAfter))}
   arr.put(org.json.JSONArray().put(line.time).put(line.text).put(wa))}
  val ed=prefs.edit()
  prefs.all.keys.filter{it.startsWith("${s.id}_")&&it!=key}.forEach{ed.remove(it)}
  ed.putString(key,org.json.JSONObject().put("src",doc.source).put("lines",arr).toString())
   .apply()}catch(e:Exception){}
 return doc}
fun loadLyricDoc(ctx:Context,s:Song):LyricDoc{
 // 1. Berkas lirik lokal di sebelah lagu selalu menang.
 for((f,ext) in exactLyricFiles(s))
  try{val r=parseLyrics(repairMojibake(decodeLyricBytes(f.readBytes())))
   if(r.isNotEmpty())return LyricDoc(r,ext.uppercase())}catch(e:Exception){}
 // 2. Lirik embedded di dalam tag berkas.
 embeddedLyrics(ctx,s)?.let{val r=parseLyrics(repairMojibake(it))
  if(r.isNotEmpty())return LyricDoc(r,"EMBEDDED")}
 // 3. Cache Room hasil provider, 4. baru jaringan (sekali per lagu).
 LyricsMulti.cached(s)?.let{return it}
 LyricsMulti.fetch(s)?.let{return it}
 return LyricDoc(emptyList(),"")
}
fun loadLyricLines(ctx:Context,s:Song):List<Pair<Long,String>> =
 loadLyricDocCached(ctx,s).lines.map{it.time to it.text}
@Composable fun MiniLyricLine(s:Song,posState:State<Long>,accent:Color){
 val ctx=LocalContext.current
 val prefs=remember{ctx.getSharedPreferences("mplayer",0)}
 if(!prefs.getBoolean("lirikMini",true))return
 var lines by remember(s.id){mutableStateOf<List<Pair<Long,String>>>(
  LyricCache.get(s.id)?.lines?.map{it.time to it.text}?:emptyList())}
 LaunchedEffect(s.id){if(lines.isEmpty())lines=withContext(Dispatchers.IO){loadLyricLines(ctx,s)}}
 val pos=posState.value
 val line=lines.lastOrNull{it.first in 0..pos}?.second?:""
 if(line.isNotBlank())Text(line,color=accent,fontWeight=FontWeight.SemiBold,
  modifier=Modifier.padding(horizontal=14.dp,vertical=6.dp),
  lineHeight=18.sp,textAlign=androidx.compose.ui.text.style.TextAlign.Center,
  style=MaterialTheme.typography.bodyMedium.copy(shadow=when{
   false->androidx.compose.ui.graphics.Shadow(accent,
    androidx.compose.ui.geometry.Offset(0f,0f),18f)
   else->null}))}
@Composable fun LyricsPanel(s:Song,posState:State<Long>,accent:Color,actions:Actions){
 val ctx=LocalContext.current
 val prefs=remember{ctx.getSharedPreferences("mplayer",0)}
 var doc by remember(s.id){mutableStateOf<LyricDoc?>(LyricCache.get(s.id))}
 var showLyricSettings by remember{mutableStateOf(false)}
 LaunchedEffect(s.id){if(doc==null)doc=withContext(Dispatchers.IO){loadLyricDocCached(ctx,s)}}
 val list=doc?.lines
 when{
  // Panel lirik tidak lagi pakai kartu kaca. Latar pemutar selalu gelap
  // (Sampul/Dinamis/Polos), jadi kaca pekat di sini cuma jadi kotak terang
  // di layar gelap: di tema terang malah lavender dan teks putihnya hilang.
  // Salt juga begini, lirik langsung di atas ambient dengan scrim tipis.
  list==null->Box(Modifier.fillMaxSize()
   .padding(horizontal=24.dp,vertical=24.dp),contentAlignment=Alignment.Center){
   YumaShimmerLines(Modifier.fillMaxWidth(),5)}
  list.isEmpty()->Box(Modifier.fillMaxSize()
   .padding(horizontal=24.dp),
   contentAlignment=Alignment.Center){
   Text("Lirik tidak tersedia",
    color=Color.White.copy(alpha=.75f),
    textAlign=androidx.compose.ui.text.style.TextAlign.Center)}
  else->{
   val timed=list.any{it.time>=0}
   val pos=posState.value
   val curIdx=if(timed)list.indexOfLast{it.time in 0..pos} else -1
   val focusIdx=if(timed)maxOf(curIdx,0) else -1
   val state=rememberLazyListState()
   // Manual hanya dari tarikan jari user. Scroll program (animateScrollToItem)
   // dulu ikut menandai manual 4 detik, baris berikutnya ke-skip lalu loncat.
   val dragged by state.interactionSource.collectIsDraggedAsState()
   var manualUntil by remember(s.id){mutableLongStateOf(0L)}
   LaunchedEffect(dragged){if(dragged)manualUntil=System.currentTimeMillis()+4000}
   val center=true
   val base=prefs.getFloat("lirikUkuranPx",
    when(prefs.getString("lirikUkuran","Sedang")){"Kecil"->14f;"Besar"->19f;else->17f}).sp
   val density=androidx.compose.ui.platform.LocalDensity.current
   var synced by remember(s.id){mutableStateOf(false)}
   BoxWithConstraints(Modifier.fillMaxSize()){
    // Box di dalam menutupi receiver BoxWithConstraints, jadi tinggi
    // viewport ditangkap dulu sebelum masuk Box.
    val lyricViewportHeight=maxHeight
    // Tengah presisi dari ukuran baris aktif yang terukur, bukan offset
    // tebakan: geser selisih pusat baris ke pusat viewport.
    LaunchedEffect(focusIdx,center,lyricViewportHeight){
     if(focusIdx>=0&&prefs.getBoolean("lirikSinkron",true)&&
      System.currentTimeMillis()>manualUntil)
      try{
       if(!center){state.animateScrollToItem(focusIdx,-40);return@LaunchedEffect}
       if(!synced){state.scrollToItem(focusIdx);synced=true;delay(50)}
       val info=state.layoutInfo
       val item=info.visibleItemsInfo.firstOrNull{it.index==focusIdx}
       if(item==null)state.animateScrollToItem(focusIdx)
       else{
        val viewportCenter=(info.viewportStartOffset+info.viewportEndOffset)/2f
        val delta=(item.offset+item.size/2f)-viewportCenter
        if(abs(delta)>1f)state.animateScrollBy(delta,tween(680,easing=FastOutSlowInEasing))}}
      catch(e:Exception){}}
    val weight=when(prefs.getString("lirikKetebalan","Tebal")){
     "Biasa"->FontWeight.Medium;"Sangat Tebal"->FontWeight.ExtraBold;else->FontWeight.Bold}
    val blurOn=prefs.getBoolean("lirikBlur",true)
    val karaoke=prefs.getBoolean("lirikKaraoke",true)
    // LyricsTextWrapping tetap: teks membungkus di padding 24, baris
    // sekunder alpha bertahap. Panelnya sekarang transparan (tanpa kaca),
    // cuma scrim tipis, jadi lirik duduk langsung di ambient pemutar.
    Box(Modifier.fillMaxSize()){
    LazyColumn(state=state,modifier=Modifier.fillMaxSize()
     .graphicsLayer{alpha=0.99f}
     .drawWithContent{drawContent()
      drawRect(brush=Brush.verticalGradient(
       0f to Color.Transparent,0.16f to Color.Black,
       0.84f to Color.Black,1f to Color.Transparent),
       blendMode=BlendMode.DstIn)},
     contentPadding=PaddingValues(start=24.dp,end=24.dp,
      top=if(center)lyricViewportHeight/2 else 16.dp,
      bottom=if(center)lyricViewportHeight/2 else 16.dp)){
     itemsIndexed(list,key={i,line->"$i-${line.time}"}){i,line->
      val dist=if(focusIdx<0)0 else abs(i-focusIdx)
      val active=i==focusIdx
      // Ukuran/alpha/blur/geser beranimasi, tidak loncat saat baris berganti.
      val scale by animateFloatAsState(if(active)1.03f else 1f,
       tween(480,easing=FastOutSlowInEasing),label="lyricScale")
      val alpha by animateFloatAsState(
       when{active->1f;dist==1->.78f;dist==2->.58f;else->.44f},
       tween(480,easing=FastOutSlowInEasing),label="lyricAlpha")
      val blurDp by animateDpAsState(
       if(blurOn&&!active&&dist>=1&&Build.VERSION.SDK_INT>=31)(minOf(dist,3)*2).dp else 0.dp,
       tween(480,easing=FastOutSlowInEasing),label="lyricBlur")
      // Warna karaoke sebaris putih: di baris aktif, kata yang sudah
      // lewat putih tebal, kata yang sedang jalan menyapu putih
      // kiri-ke-kanan, kata sesudahnya coklat dynamic tipis. Putih
      // hanya sebaris aktif; pindah baris, baris lama balik coklat.
      val shown=if(karaoke&&active&&curIdx>=0&&line.words.isNotEmpty())
       buildAnnotatedString{
        line.words.forEachIndexed{wi,w->
         val next=line.words.getOrNull(wi+1)?.time?:(w.time+600)
         when{
          pos>=next->withStyle(SpanStyle(color=Color.White,
           fontWeight=FontWeight.ExtraBold)){append(w.text)}
          pos in w.time until next->{
           val prog=((pos-w.time).toFloat()/(next-w.time).coerceAtLeast(1))
            .coerceIn(0f,1f)
           val cut=(prog*w.text.length).toInt().coerceIn(0,w.text.length)
           withStyle(SpanStyle(color=Color.White,
            fontWeight=FontWeight.ExtraBold)){append(w.text.take(cut))}
           withStyle(SpanStyle(color=accent.copy(alpha=.75f),
            fontWeight=FontWeight.Light)){append(w.text.drop(cut))}}
          else->withStyle(SpanStyle(color=accent.copy(alpha=.75f),
           fontWeight=FontWeight.Light)){append(w.text)}}
         if(w.spaceAfter&&wi<line.words.size-1)append(" ")}}
       else buildAnnotatedString{append(line.text.ifBlank{"♪"})}
      Text(shown,
       color=if(active)Color.White else Color.White.copy(alpha=alpha),
       fontWeight=if(active)FontWeight.ExtraBold else FontWeight.Medium,
       fontSize=base,lineHeight=base*1.35f,
       textAlign=when(prefs.getString("lirikRata","Tengah")){
        "Kiri"->androidx.compose.ui.text.style.TextAlign.Start
        "Kanan"->androidx.compose.ui.text.style.TextAlign.End
        else->androidx.compose.ui.text.style.TextAlign.Center},
       modifier=Modifier.fillMaxWidth().background(Color.Transparent)
        .graphicsLayer{scaleX=scale;scaleY=scale}
        .blur(blurDp)
        .clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null,enabled=line.time>=0){actions.seek(line.time)}
        .padding(horizontal=24.dp,vertical=8.dp))}}
    // EM pojok bawah: diklik keluar panel setting lirik.
    if(doc!!.source.isNotBlank())Text(
     if(doc!!.source=="EMBEDDED")"EM" else doc!!.source,style=MaterialTheme.typography.labelMedium,lineHeight=13.sp,
     fontWeight=FontWeight.ExtraBold,color=Color.White,
     modifier=Modifier.align(Alignment.BottomEnd).padding(end=24.dp,bottom=2.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(Color.Black.copy(alpha=.28f))
      .border(0.5.dp,Color.White.copy(alpha=.14f),RoundedCornerShape(6.dp))
      .noRippleClick{showLyricSettings=true}
      .padding(horizontal=8.dp,vertical=3.dp))}}
  }
 }
 // Tanpa X: tutup lewat tarik turun, ketuk luar, atau tombol kembali.
 // Padding isi +8dp menyelaraskan label/toggle/slider dengan judul di 20dp
 // dari tepi sheet (sebelumnya judul 20dp, isi 12dp, selisih 8dp).
 if(showLyricSettings)FloatSheet("Pengaturan",{showLyricSettings=false},maxH=430,showClose=false){
  Column(Modifier.padding(horizontal=8.dp)){
  PrefSlider(prefs,"lirikUkuranPx","Ukuran teks",17f,13f..26f,accent){
   "${it.toInt()} sp"}
  
  ValueChips(prefs,"lirikKetebalan",listOf("Biasa","Tebal","Sangat Tebal"),"Tebal",
   label="Ketebalan font",rowMinHeight=58.dp)
  PrefSwitch(prefs,"lirikBlur","Efek kabur",true)
  PrefSwitch(prefs,"lirikKaraoke","Karaoke kata demi kata",true)
  PrefSwitch(prefs,"lirikMini","Mini di pemutar",true)
  ValueChips(prefs,"lirikRata",listOf("Kiri","Tengah","Kanan"),"Tengah",label="Perataan",rowMinHeight=58.dp)
  PrefSwitch(prefs,"lirikSinkron","Sinkronisasi",true)
  
  }
}
}
// ---------- Pengaturan: grup sim, tanpa judul seksi, nilai kanan ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable fun ValueChips(prefs:SharedPreferences,key:String,options:List<String>,def:String,label:String="",rowMinHeight:Dp=0.dp){
 var v by remember(key){mutableStateOf(prefs.getString(key,def)!!.let{
  if(it in options)it else if(key=="gayaPemutar"&&it=="Piringan")"Lingkaran" else def})}
 var open by remember{mutableStateOf(false)}
 var rowH by remember{mutableIntStateOf(0)}
 val density=androidx.compose.ui.platform.LocalDensity.current
 Box{
  // Baris ringkas: ikon netral 40, label 16sp, nilai dalam pil ramping.
  Row(Modifier.fillMaxWidth().padding(bottom=8.dp).heightIn(min=maxOf(rowMinHeight,60.dp))
   .clip(RoundedCornerShape(20.dp))
   .glassBg(RoundedCornerShape(20.dp),useHaze=false,subtle=true)
   .onSizeChanged{rowH=it.height}
   .noRippleClick{open=true}
   .padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
   PrefIconBox(prefIcon(label));Spacer(Modifier.width(12.dp))
   Column(Modifier.weight(1f)){
    Text(label,style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),
     fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
    Spacer(Modifier.height(4.dp))
    Row(Modifier.clip(ShapePill)
     .glassBg(ShapePill,useHaze=false,subtle=true)
     .padding(horizontal=10.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
     Text(v,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,
      color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
     Spacer(Modifier.width(4.dp))
     YumaIcon(R.drawable.yuma_expand_more,MaterialTheme.colorScheme.onSurfaceVariant,14.dp)}}
   Icon(Icons.Outlined.ChevronRight,null,
    tint=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f),
    modifier=Modifier.size(18.dp))}
  // Pilihan pendek: popup kecil nempel di bawah baris ini, rata tepi
  // kanannya, bukan dialog melayang di tengah layar.
  if(open)SmallChoicePopup(options.map{it to it},v,
   with(density){rowH.toDp()},false,
   {opt->v=opt;prefs.edit().putString(key,opt).apply();open=false},{open=false})}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun PrefSlider(prefs:SharedPreferences,key:String,label:String,def:Float,
 range:ClosedFloatingPointRange<Float>,accent:Color,format:(Float)->String){
 var v by remember(key){mutableFloatStateOf(prefs.getFloat(key,def))}
 val haptics=LocalYumaHaptics.current
 Column(Modifier.fillMaxWidth().padding(bottom=8.dp).clip(RoundedCornerShape(20.dp))
  .glassBg(RoundedCornerShape(20.dp),useHaze=false,subtle=true)
  .padding(horizontal=12.dp,vertical=10.dp)){
 Row(verticalAlignment=Alignment.CenterVertically){
  PrefIconBox(prefIcon(label));Spacer(Modifier.width(12.dp))
  Text(label,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),
   fontWeight=FontWeight.SemiBold)
  Text(format(v),Modifier.clip(ShapePill)
   .background(accent.copy(alpha=.22f))
   .border(0.5.dp,accent.copy(alpha=.35f),ShapePill)
   .padding(horizontal=10.dp,vertical=4.dp),
   style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,color=accent)}
 Slider(v,{nv->val was=format(v);v=nv;prefs.edit().putFloat(key,nv).apply()
   if(format(nv)!=was)haptics.segmentTick()},valueRange=range,
  modifier=Modifier.height(40.dp),
  thumb={Box(Modifier.size(22.dp).shadow(3.dp,CircleShape).clip(CircleShape)
    .background(accent).border(0.5.dp,Color.Black.copy(alpha=.2f),CircleShape),
    contentAlignment=Alignment.Center){
    Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha=.9f)))}},
  track={st->Box(Modifier.fillMaxWidth().height(8.dp).clip(ShapePill)
    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha=.72f))){
    val f=((v-range.start)/(range.endInclusive-range.start)).coerceIn(0f,1f)
    Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(ShapePill).background(accent))}},
  colors=SliderDefaults.colors(thumbColor=accent,activeTrackColor=accent,
   inactiveTrackColor=MaterialTheme.colorScheme.surfaceContainerHighest))}}
@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable fun ThinSlider(value:Float,onValueChange:(Float)->Unit,accent:Color,modifier:Modifier=Modifier,min:Float=0f,max:Float=100f,enabled:Boolean=true){Slider(value=value,onValueChange=onValueChange,enabled=enabled,valueRange=min..max,modifier=modifier.height(28.dp),thumb={Box(Modifier.size(14.dp).clip(CircleShape).background(accent))},track={st->val f=((st.value-st.valueRange.start)/(st.valueRange.endInclusive-st.valueRange.start)).coerceIn(0f,1f);Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(accent.copy(alpha=.22f))){Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(accent))}})} @Composable fun GaleriBg(path:String,blur:Int){val bmp=remember(path){runCatching{if(path.isBlank())null else{val f=java.io.File(path);if(!f.exists())null else{val o=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true};android.graphics.BitmapFactory.decodeFile(path,o);var s=1;while(o.outWidth/s>1440||o.outHeight/s>2560)s*=2;android.graphics.BitmapFactory.decodeFile(path,android.graphics.BitmapFactory.Options().apply{inSampleSize=s})}}}.getOrNull()};Box(Modifier.fillMaxSize().background(Color.Black)){if(bmp!=null){val r=(blur.coerceIn(0,100)/100f*40f).dp;Image(bitmap=bmp.asImageBitmap(),contentDescription=null,modifier=Modifier.fillMaxSize().graphicsLayer{scaleX=1.08f;scaleY=1.08f}.then(if(r>0.dp)Modifier.blur(r) else Modifier),contentScale=ContentScale.Crop)};Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.45f)))}} @OptIn(ExperimentalMaterial3Api::class) @Composable fun SettingsScreen(ctx:Context,prefs:SharedPreferences,settings:Settings,
 onSettings:(Settings)->Unit,player:ExoPlayer,accent:Color,current:Song?,queue:List<Song>,
 currentIndex:Int,actions:Actions,sleepEnd:Long,sleepEndOfTrack:Boolean,
 section:String,onSection:(String)->Unit,onImported:()->Unit){
 val snackbar=remember{SnackbarHostState()}
 val haptics=LocalYumaHaptics.current
 var sub by remember(section){mutableStateOf("")}
 BackHandler(enabled=sub.isNotBlank()){sub=""}
 Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.TopCenter){
 val listState=rememberLazyListState()
 LazyColumn(state=listState,modifier=Modifier.widthIn(max=520.dp).fillMaxWidth()
   .padding(horizontal=Edge).yumaFadingEdge(scrolled=rememberListScrolled(listState)),
  contentPadding=PaddingValues(top=8.dp,bottom=124.dp)){
  item{
   when{
    section=="home"->{
     val rows=listOf(
      Triple("display",Icons.Outlined.Palette,when(settings.themeMode){"light"->"Terang";"system"->"Sistem";else->"Gelap"}),
      Triple("lirik",Icons.Outlined.Lyrics,if(settings.lyricsOn)"Aktif" else "Mati"),
      Triple("playback",Icons.Outlined.PlayCircle,""),
      Triple("shizuku",Icons.Outlined.Sync,if(settings.systemWide)"Aktif" else "Mati"),Triple("backup",Icons.Outlined.Backup,""))
     val titles=mapOf(
      "display" to "Tampilan & Pemutar","lirik" to "Lirik",
      "playback" to "Pemutaran","shizuku" to "Shizuku","backup" to "Backup & Pulihkan")
     GroupCard(padV=12.dp){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){rows.forEach{t->
       Row(Modifier.fillMaxWidth().clip(ShapeCard).glassBg(ShapeCard,useHaze=false,subtle=true).border(0.5.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=.22f),ShapeCard).heightIn(min=48.dp).noRippleClick{onSection(t.first)}.padding(start=14.dp,end=12.dp,top=12.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically){
        PrefIconBox(t.second);Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)){
         Text(titles[t.first]?:t.first,style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),
          fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
         if(t.third.isNotBlank()){Spacer(Modifier.height(4.dp))
          Text(t.third,Modifier.clip(ShapePill)
           .glassBg(ShapePill,useHaze=false,subtle=true)
           .padding(horizontal=10.dp,vertical=4.dp),
           style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,
           color=MaterialTheme.colorScheme.onSurfaceVariant)}}
        Icon(Icons.Outlined.ChevronRight,null,
         tint=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f),
         modifier=Modifier.size(20.dp))}}}}} section=="shizuku"->{ var shizukuTick by remember{mutableStateOf(0)};LaunchedEffect(Unit){while(true){kotlinx.coroutines.delay(1000);shizukuTick++}};GroupCard{ SettingSwitch("MEQ",settings.systemWide,true){onSettings(settings.copy(systemWide=it));if(it)SystemWide.connect(ctx)};Row(verticalAlignment=Alignment.CenterVertically){val szStatus=remember(shizukuTick){SystemWide.status(ctx)};Text(szStatus,Modifier.weight(1f),color=if(szStatus.contains("terhubung")||szStatus=="Shizuku siap")Color(0xFFFF9800) else Color.Red);TextButton(onClick={onSettings(settings.copy(systemWide=true));SystemWide.connect(ctx);shizukuTick++}){Text("Hubungkan / izin")}} }};section=="display"->{
     // Dua card saja: TAMPILAN dan PEMUTAR. Label kategori di luar card,
     // baris di dalam card tanpa kotak kaca sendiri supaya tidak terbaca
     // sebagai card bertumpuk.
     val dn=androidx.compose.ui.platform.LocalDensity.current
     var wallpaper by remember{mutableStateOf(prefs.getString("wallpaperPemutar","Sampul")!!.let{
      if(it in listOf("Sampul","Dinamis","Polos"))it else "Sampul"})}
     var gaya by remember{mutableStateOf(prefs.getString("gayaPemutar","Bawaan")!!.let{
      if(it=="Lingkaran"||it=="Piringan")"Lingkaran" else "Kotak"})}
     var sens by remember{mutableStateOf(prefs.getString("gesturSensitivitas","Sedang")!!.let{
      if(it in listOf("Rendah","Sedang","Tinggi"))it else "Sedang"})}
     var sensOpen by remember{mutableStateOf(false)}
     var sensH by remember{mutableIntStateOf(48)}
     val galeriScope=rememberCoroutineScope();val galeriPicker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){uri->if(uri!=null)galeriScope.launch(Dispatchers.IO){runCatching{val dest=java.io.File(ctx.filesDir,"galeri_bg_"+System.currentTimeMillis()+".jpg");ctx.contentResolver.openInputStream(uri)?.use{input->dest.outputStream().use{out->input.copyTo(out)}}?:error("stream kosong");val old=settings.galeriPath;withContext(Dispatchers.Main){onSettings(settings.copy(bgUtama="Galeri",galeriPath=dest.absolutePath))};if(old.isNotBlank()&&old!=dest.absolutePath)runCatching{java.io.File(old).delete()}}}};SetSection("Tampilan",top=0.dp)
     GroupCard(padV=12.dp){
      
      SegmentedRow(listOf("Sistem","Terang","Gelap"),
       when(settings.themeMode){"light"->"Terang";"system"->"Sistem";else->"Gelap"}){
       val id=when(it){"Terang"->"light";"Sistem"->"system";else->"dark"}
       onSettings(settings.copy(themeMode=id))}
      SegmentedRow(listOf("Sampul","Sistem","Manual"),
       when(settings.accentSource){"system"->"Sistem";"manual"->"Manual";else->"Sampul"}){
       val id=when(it){"Sistem"->"system";"Manual"->"manual";else->"cover"}
       onSettings(settings.copy(accentSource=id,dynAccent=id=="cover"))}
      AnimatedVisibility(visible=settings.accentSource=="manual",
       enter=expandVertically(tween(180))+fadeIn(tween(150)),
       exit=shrinkVertically(tween(180))+fadeOut(tween(120))){
       MaterialYouPicker(settings.accentSeed){onSettings(settings.copy(accentSeed=it))}}
      LabelRow("Background utama")
      SegmentedRow(listOf("Polos","Galeri","Hexa","Baso"),
       when(settings.bgUtama){"Gelap"->"Polos";"Sarang"->"Hexa";else->settings.bgUtama}){
       onSettings(settings.copy(bgUtama=when(it){"Polos"->"Gelap";"Hexa"->"Sarang";else->it}))}
      AnimatedVisibility(visible=settings.bgUtama=="Galeri",enter=expandVertically(tween(300,easing=CubicBezierEasing(0.42f,0f,0.58f,1f)))+fadeIn(tween(220)),exit=shrinkVertically(tween(300,easing=CubicBezierEasing(0.42f,0f,0.58f,1f)))+fadeOut(tween(160))){Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){Text("Blur",style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),fontWeight=FontWeight.SemiBold);ThinSlider(settings.galeriBlur.toFloat(),{onSettings(settings.copy(galeriBlur=it.toInt()))},accent,Modifier.weight(1f).padding(horizontal=12.dp),0f,100f);Text("Pilih foto",Modifier.clip(ShapePill).glassBg(ShapePill,useHaze=false,subtle=true).noRippleClick{galeriPicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))}.padding(horizontal=12.dp,vertical=6.dp),style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,color=accent)}};AnimatedVisibility(visible=settings.bgUtama=="Sarang"&&settings.themeMode=="dark",enter=expandVertically(tween(300,easing=CubicBezierEasing(0.42f,0f,0.58f,1f)))+fadeIn(tween(220)),exit=shrinkVertically(tween(300,easing=CubicBezierEasing(0.42f,0f,0.58f,1f)))+fadeOut(tween(160))){Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){Text("Gelap",style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),fontWeight=FontWeight.SemiBold);ThinSlider(settings.dotDark.toFloat(),{onSettings(settings.copy(dotDark=it.toInt()))},accent,Modifier.weight(1f).padding(horizontal=12.dp),0f,100f)}};AnimatedVisibility(visible=settings.bgUtama=="Baso",enter=expandVertically(tween(300,easing=CubicBezierEasing(0.42f,0f,0.58f,1f)))+fadeIn(tween(220)),exit=shrinkVertically(tween(300,easing=CubicBezierEasing(0.42f,0f,0.58f,1f)))+fadeOut(tween(160))){Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){Text("Jumlah",style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),fontWeight=FontWeight.SemiBold);ThinSlider(settings.basoCount.toFloat(),{onSettings(settings.copy(basoCount=(it+0.5f).toInt().coerceIn(1,5)))},accent,Modifier.weight(1f).padding(horizontal=12.dp),1f,5f)}}
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){SettingSwitch("Kaca",settings.materialBlur){onSettings(settings.copy(materialBlur=it))}
      };Box(Modifier.weight(1f)){SettingSwitch("Getar",settings.haptics){onSettings(settings.copy(haptics=it))}}}
      // Ukuran font: baris diklik, dropdown kecil gaya Salt nempel di atas baris, centang yang aktif.
var fontOpen by remember{mutableStateOf(false)};Box{
      Row(Modifier.fillMaxWidth().heightIn(min=48.dp).noRippleClick(label="Ukuran font"){fontOpen=!fontOpen},verticalAlignment=Alignment.CenterVertically){
       Text("Ukuran font",Modifier.weight(1f),
        style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),fontWeight=FontWeight.SemiBold)
       Text(when{settings.fontScale<0.95f->"Kecil";settings.fontScale<1.1f->"Sedang";else->"Besar"},
        style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Bold);Icon(Icons.Outlined.ExpandMore,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
      if(fontOpen)SmallChoicePopup(listOf("kecil" to "Kecil","sedang" to "Sedang","besar" to "Besar"),when{settings.fontScale<0.95f->"kecil";settings.fontScale<1.1f->"sedang";else->"besar"},48.dp,above=true,onPick={id->onSettings(settings.copy(fontScale=when(id){"kecil"->0.9f;"besar"->1.2f;else->1f}));fontOpen=false},onDismiss={fontOpen=false})}
       
       
     }
     SetSection("Pemutar")
     GroupCard(padV=12.dp){
      LabelRow("Pemutar Mini")
      SegmentedRow(listOf("Kapsul","Klasik"),if(settings.miniClassic)"Klasik" else "Kapsul"){
       onSettings(settings.copy(miniClassic=it=="Klasik"))}
      LabelRow("Background pemutar")
      SegmentedRow(listOf("Sampul","Dinamis","Polos"),wallpaper){
       wallpaper=it;prefs.edit().putString("wallpaperPemutar",it).apply()}
      LabelRow("Gaya Pemutar")
      SegmentedRow(listOf("Kotak","Lingkaran"),gaya){
       gaya=it;prefs.edit().putString("gayaPemutar",it).apply()}
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){PrefSwitch(prefs,"spin","Sampul berputar",true)};Box(Modifier.weight(1f)){SettingSwitch("Layar tetap aktif",settings.keepScreen){onSettings(settings.copy(keepScreen=it))}}}
Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){SettingSwitch("Mode Imersi",settings.immersion){onSettings(settings.copy(immersion=it))}};Box(Modifier.weight(1f)){SettingSwitch("Gestur",settings.gestures){onSettings(settings.copy(gestures=it))}}}
Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){PrefSwitch(prefs,"gesturGeserHalaman","Geser samping",true)};Box(Modifier.weight(1f)){PrefSwitch(prefs,"gesturNaikAntrean","Geser naik",true)}}
var sens by remember{mutableStateOf(prefs.getString("gesturSensitivitas","Sedang")?:"Sedang")};var sensOpen by remember{mutableStateOf(false)};var sensH by remember{mutableStateOf(0)};val dn=androidx.compose.ui.platform.LocalDensity.current;Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){PrefSwitch(prefs,"gesturKetukDua","Ketuk dua kali",true)};Box(Modifier.weight(1f)){Row(Modifier.fillMaxWidth().padding(bottom=8.dp).heightIn(min=60.dp).clip(ShapePill).glassBg(ShapePill,useHaze=false,subtle=true).onSizeChanged{sensH=it.height}.noRippleClick(haptic=YumaHaptic.Segment){sensOpen=true}.padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Sensitivitas gestur",style=MaterialTheme.typography.bodyLarge.copy(fontSize=16.sp),fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis);Text(sens,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)};Icon(Icons.Outlined.ExpandMore,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)};if(sensOpen)SmallChoicePopup(listOf("Rendah" to "Rendah","Sedang" to "Sedang","Tinggi" to "Tinggi"),sens,with(dn){sensH.toDp()},false,{v->sens=v;prefs.edit().putString("gesturSensitivitas",v).apply();sensOpen=false},{sensOpen=false})}}
     }
    }
    section=="lirik"->{
     Spacer(Modifier.height(4.dp));GroupCard{
      SettingSwitch("Aktif",settings.lyricsOn){onSettings(settings.copy(lyricsOn=it))}
      PrefSlider(prefs,"lirikUkuranPx","Ukuran teks",17f,13f..26f,accent){
       "${it.toInt()} sp"}
      
      ValueChips(prefs,"lirikKetebalan",listOf("Biasa","Tebal","Sangat Tebal"),"Tebal",
       label="Ketebalan font")
      PrefSwitch(prefs,"lirikBlur","Efek kabur",true)
      PrefSwitch(prefs,"lirikKaraoke","Karaoke kata demi kata",true)
      PrefSwitch(prefs,"lirikMini","Mini di pemutar",true)
      ValueChips(prefs,"lirikRata",listOf("Kiri","Tengah","Kanan"),"Tengah",label="Perataan")
      PrefSwitch(prefs,"lirikSinkron","Sinkronisasi",true)
      
      }
     SetSection("Mengambang");GroupCard{
      SettingSwitch("Desktop",settings.lyricDesktop){
       onSettings(settings.copy(lyricDesktop=it))
       if(it){if(Build.VERSION.SDK_INT>=23&&!android.provider.Settings.canDrawOverlays(ctx))
         try{ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
          Uri.parse("package:"+ctx.packageName)))}catch(e:Exception){}
        try{ctx.startService(Intent(ctx,PlaybackService::class.java))}catch(e:Exception){}}}
      PrefSwitch(prefs,"lyricNotif","Panel notifikasi",true)
      var statusOn by remember{mutableStateOf(prefs.getBoolean("lyricStatus",false))}
      if(false)SettingSwitch("Status bar",statusOn){
       statusOn=it;prefs.edit().putBoolean("lyricStatus",it).apply()
       if(it){if(Build.VERSION.SDK_INT>=23&&!android.provider.Settings.canDrawOverlays(ctx))
         try{ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
          Uri.parse("package:"+ctx.packageName)))}catch(e:Exception){}
        try{ctx.startService(Intent(ctx,PlaybackService::class.java))}catch(e:Exception){}}}}}
    section=="playback"->{
     Spacer(Modifier.height(4.dp));GroupCard{
     Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Box(Modifier.weight(1f)){SettingSwitch("Pemutaran Otomatis",settings.autoplay){onSettings(settings.copy(autoplay=it))}}
     Box(Modifier.weight(1f)){PrefSwitch(prefs,"bukaPemutarMulai","Buka layar putar",false)}}
     Row(Modifier.fillMaxWidth().padding(vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
      Text("Mode Ulang",Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.SemiBold)
      listOf(0 to "Mati",2 to "Semua",1 to "Satu").forEach{(id,label)->
       Text(label,Modifier.clip(ShapePill)
        .then(if(settings.repeat==id)Modifier.background(accent)
         else Modifier.glassBg(ShapePill,useHaze=false,subtle=true))
        .noRippleClick{onSettings(settings.copy(repeat=id))}
        .padding(horizontal=12.dp,vertical=7.dp),style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Bold,
        color=if(settings.repeat==id)Color(0xFF171310) else MaterialTheme.colorScheme.onSurfaceVariant)
       Spacer(Modifier.width(6.dp))}}
     Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Box(Modifier.weight(1f)){SettingSwitch("Acak",settings.shuffle){onSettings(settings.copy(shuffle=it))}};Box(Modifier.weight(1f)){PrefSwitch(prefs,"timerTungguLagu","Tunggu lagu selesai",false)}}
     SetSection("Timer Tidur")
     ValueChips(prefs,"timerBawaan",
      listOf("Mati","15 menit","30 menit","45 menit","60 menit","90 menit"),"Mati",label="Bawaan")
     MenuRow(Icons.Outlined.PlayArrow,"Mulai sekarang",accent){
      val m=(prefs.getString("timerBawaan","Mati")!!).filter{it.isDigit()}.toIntOrNull()?:0
      actions.setSleep(if(m>0&&prefs.getBoolean("timerTungguLagu",false))-1 else m)}
     SetSection("Notifikasi")
     Row(Modifier.padding(vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
      Column(Modifier.weight(1f)){
       Text("Notifikasi pemutaran",style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.SemiBold)
       Text("Notifikasi & layar kunci",style=MaterialTheme.typography.bodyMedium,
        color=MaterialTheme.colorScheme.onSurfaceVariant)}
      if(Build.VERSION.SDK_INT>=33){
       val notifPerm=rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()){}
       Text("Izinkan",Modifier.clip(ShapePill)
        .background(accent).noRippleClick{notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)}
        .padding(horizontal=16.dp,vertical=9.dp),fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.bodyMedium,
        color=if(accent.luminance()>0.45f)Color(0xFF171310) else Color.White)}}
     Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Box(Modifier.weight(1f)){PrefSwitch(prefs,"notifLyricBtn","Tombol lirik",true)}
     Box(Modifier.weight(1f)){PrefSwitch(prefs,"notifCloseBtn","Tombol tutup",true)}}}}
    section=="backup"->{
     Spacer(Modifier.height(4.dp))
     BackupSection(ctx,prefs,settings,onSettings,onImported,snackbar)
     SetSection("Cache Sampul")
     CacheSection(prefs,snackbar,actions)}
    else->GroupCard{Text("—")}
   }
   Spacer(Modifier.height(24.dp))
  }
 }
 SnackbarHost(snackbar,Modifier.align(Alignment.BottomCenter).padding(bottom=96.dp)){data->
   Snackbar(data,modifier=Modifier.glassBg(ShapePill,useHaze=false,solid=true),
    containerColor=Color.Transparent,contentColor=MaterialTheme.colorScheme.onSurface,shape=ShapePill)}
 }
}

// ---------- Backup v2: lengkap, portabel, atomik (temuan 7) ----------
// Identitas lagu portabel: path + judul/artis/durasi, bukan ID MediaStore
// yang berubah saat pindah HP/rescan. Impor format lama (ids) tetap dibaca.
fun songRefJson(sg:Song)=JSONObject().put("path",sg.path).put("title",sg.title)
 .put("artist",sg.artist).put("album",sg.album).put("duration",sg.duration)
fun matchSongRef(r:SongRef,songs:List<Song>):Song?=
 matchSongRef(JSONObject().put("path",r.path).put("title",r.title).put("artist",r.artist)
  .put("album",r.album).put("duration",r.duration),songs)
fun matchSongRef(o:JSONObject,songs:List<Song>):Song?{
 val path=o.optString("path");val title=o.optString("title")
 val artist=o.optString("artist");val dur=o.optLong("duration",-1)
 if(path.isNotBlank())songs.firstOrNull{it.path==path}?.let{return it}
 val byName=songs.filter{it.title.equals(title,true)&&it.artist.equals(artist,true)}
 if(byName.size==1)return byName[0]
 if(dur>0)byName.firstOrNull{kotlin.math.abs(it.duration-dur)<2000}?.let{return it}
 val fileName=path.substringAfterLast('/')
 if(fileName.isNotBlank())songs.filter{File(it.path).name.equals(fileName,true)}
  .let{if(it.size==1)return it[0]
   if(dur>0)it.firstOrNull{sg->kotlin.math.abs(sg.duration-dur)<2000}?.let{sg->return sg}}
 return byName.firstOrNull()}
fun settingsToJson(s:Settings):JSONObject{
 val o=JSONObject()
 o.put("themeMode",s.themeMode).put("dynAccent",s.dynAccent).put("accentSource",s.accentSource)
  .put("accentName",s.accentName).put("accentSeed",s.accentSeed).put("materialBlur",s.materialBlur).put("haptics",s.haptics)
  .put("bgUtama",s.bgUtama).put("dotDark",s.dotDark).put("galeriPath",s.galeriPath).put("galeriBlur",s.galeriBlur).put("basoCount",s.basoCount)
  .put("showCover",s.showCover).put("showFileName",s.showFileName)
  .put("showNext",s.showNext).put("gestures",s.gestures).put("gridCols",s.gridCols)
  .put("sort",s.sort).put("minDurSec",s.minDurSec).put("lang",s.lang)
  .put("eqOn",s.eqOn).put("autoEqOn",s.autoEqOn).put("eqBands",s.eqBands).put("eqGains",JSONArray(s.eqGains.map{it.toDouble()}))
  .put("presetName",s.presetName).put("preamp",s.preamp.toDouble()).put("bass",s.bass.toDouble())
  .put("virt",s.virt.toDouble()).put("reverbPreset",s.reverbPreset)
  .put("loudnessDb",s.loudnessDb.toDouble()).put("limiter",s.limiter).put("bitPerfect",s.bitPerfect).put("systemWide",s.systemWide).put("viper",s.viper).put("viperFir",s.viperFir).put("smartBassLevel",s.smartBassLevel.toDouble()).put("smartDynamicBass",s.smartDynamicBass)
  .put("automix",s.automix).put("crossfadeSec",s.crossfadeSec.toDouble()).put("gapless",s.gapless)
  .put("fade",s.fade).put("autoplay",s.autoplay).put("repeat",s.repeat).put("shuffle",s.shuffle)
  .put("fontScale",s.fontScale.toDouble()).put("lyricsOn",s.lyricsOn).put("keepScreen",s.keepScreen)
  .put("albumSort",s.albumSort).put("artistSort",s.artistSort).put("miniClassic",s.miniClassic)
  .put("convMix",s.convMix.toDouble()).put("convName",s.convName).put("replayGain",s.replayGain)
  .put("rgMode",s.rgMode).put("immersion",s.immersion).put("dlna",s.dlna)
  .put("lyricDesktop",s.lyricDesktop).put("auroraQuality",s.auroraQuality)
  .put("compressor",s.compressor).put("reverbV3",s.reverbV3).put("eqSystem",s.eqSystem)
  .put("dspSpeed",s.dspSpeed.toDouble()).put("usbExclusive",s.usbExclusive)
  .put("dacControl",s.dacControl).put("revSize",s.revSize.toDouble()).put("revTime",s.revTime.toDouble())
  .put("scanMedia",s.scanMedia).put("waveOn",s.waveOn) .put("garamEngine",s.garamEngine).put("engineTone",s.engineTone).put("experimental",s.experimental)
 return o}
fun settingsFromJson(so:JSONObject,base:Settings):Settings{
 val bands=so.optInt("eqBands",base.eqBands).let{if(it in listOf(10,15,31))it else 10}
 val gainsArr=so.optJSONArray("eqGains")
 val gains=if(gainsArr!=null)(0 until gainsArr.length()).map{gainsArr.optDouble(it,0.0).toFloat()}
  else base.eqGains
 fun d(k:String,v:Float)=so.optDouble(k,v.toDouble()).toFloat()
 // Backup lama tanpa autoEqOn: preset perangkat = Preset hidup.
 val autoImported=if(so.has("autoEqOn"))so.optBoolean("autoEqOn",base.autoEqOn)
  else so.optString("presetName",base.presetName) in devicePresetNames
 return base.copy(
  themeMode=so.optString("themeMode",base.themeMode),dynAccent=so.optBoolean("dynAccent",base.dynAccent),
  accentSource=so.optString("accentSource","").takeIf{it=="cover"||it=="system"||it=="manual"}
   ?:if(so.has("dynAccent"))(if(so.optBoolean("dynAccent",true))"cover" else "manual") else base.accentSource,
  accentName=so.optString("accentName",base.accentName),
  accentSeed=so.optInt("accentSeed",
   (accentChoices.firstOrNull{it.first==so.optString("accentName",base.accentName)}?.second
    ?:Color(base.accentSeed)).toArgb()),
  materialBlur=so.optBoolean("materialBlur",base.materialBlur),showCover=so.optBoolean("showCover",base.showCover),
  showFileName=so.optBoolean("showFileName",base.showFileName),showNext=so.optBoolean("showNext",base.showNext),
  gestures=so.optBoolean("gestures",base.gestures),gridCols=so.optInt("gridCols",base.gridCols).coerceIn(2,4),
  sort=so.optString("sort",base.sort),minDurSec=so.optInt("minDurSec",base.minDurSec),
  lang=so.optString("lang",base.lang),eqOn=if(autoImported)false else so.optBoolean("eqOn",base.eqOn),autoEqOn=autoImported,eqBands=bands,
  haptics=so.optBoolean("haptics",base.haptics),
  bgUtama=(so.optString("bgUtama",base.bgUtama).let{if(it=="DotGrid")"Sarang" else it}).takeIf{it=="Galeri"||it=="Sarang"||it=="Baso"}?:"Gelap",dotDark=so.optInt("dotDark",70).coerceIn(2,100),galeriPath=so.optString("galeriPath",base.galeriPath),galeriBlur=so.optInt("galeriBlur",base.galeriBlur).coerceIn(0,100),basoCount=so.optInt("basoCount",base.basoCount).coerceIn(1,5),
  eqGains=resample(gains,bands),presetName=so.optString("presetName",base.presetName),
  preamp=d("preamp",base.preamp),bass=d("bass",base.bass),virt=d("virt",base.virt),
  reverbPreset=so.optInt("reverbPreset",base.reverbPreset),loudnessDb=d("loudnessDb",base.loudnessDb),
  limiter=so.optBoolean("limiter",base.limiter),bitPerfect=so.optBoolean("bitPerfect",base.bitPerfect),systemWide=so.optBoolean("systemWide",base.systemWide),viper=so.optBoolean("viper",base.viper),viperFir=so.optString("viperFir",base.viperFir),smartBassLevel=so.optDouble("smartBassLevel",base.smartBassLevel.toDouble()).toFloat(),smartDynamicBass=so.optBoolean("smartDynamicBass",base.smartDynamicBass),
  automix=so.optBoolean("automix",base.automix),
  crossfadeSec=d("crossfadeSec",base.crossfadeSec).coerceIn(2f,12f),
  gapless=so.optBoolean("gapless",base.gapless),fade=so.optBoolean("fade",base.fade),
  autoplay=so.optBoolean("autoplay",base.autoplay),
  repeat=so.optInt("repeat",base.repeat).takeIf{it in listOf(0,1,2)}?:0,
  shuffle=so.optBoolean("shuffle",base.shuffle),fontScale=d("fontScale",base.fontScale).coerceIn(0.7f,1.6f),
  lyricsOn=so.optBoolean("lyricsOn",base.lyricsOn),keepScreen=so.optBoolean("keepScreen",base.keepScreen),
  albumSort=so.optString("albumSort",base.albumSort),artistSort=so.optString("artistSort",base.artistSort),
  miniClassic=so.optBoolean("miniClassic",base.miniClassic),convMix=d("convMix",base.convMix),
  convName=so.optString("convName",base.convName),replayGain=so.optBoolean("replayGain",base.replayGain),
  rgMode=so.optString("rgMode",base.rgMode).let{if(it=="album")it else "track"},
  immersion=so.optBoolean("immersion",base.immersion),dlna=so.optBoolean("dlna",base.dlna),
  lyricDesktop=so.optBoolean("lyricDesktop",base.lyricDesktop),
  auroraQuality=so.optString("auroraQuality",base.auroraQuality),
  compressor=so.optBoolean("compressor",base.compressor),reverbV3=so.optBoolean("reverbV3",base.reverbV3),
  eqSystem=so.optBoolean("eqSystem",base.eqSystem),dspSpeed=d("dspSpeed",base.dspSpeed),
  usbExclusive=so.optBoolean("usbExclusive",base.usbExclusive),dacControl=so.optBoolean("dacControl",base.dacControl),
  revSize=d("revSize",base.revSize),revTime=d("revTime",base.revTime),
  scanMedia=so.optBoolean("scanMedia",base.scanMedia),waveOn=so.optBoolean("waveOn",base.waveOn),
   garamEngine=so.optBoolean("garamEngine",base.garamEngine),experimental=so.optBoolean("experimental",base.experimental),engineTone=so.optBoolean("engineTone",base.engineTone)&& (so.optBoolean("experimental",base.experimental)||!so.optBoolean("eqOn",base.eqOn)))}
// Penerap cadangan versi 3. Semua bagian opsional: bagian yang tidak ada
// di berkas dibiarkan seperti sekarang. Identitas lagu dicocokkan lewat
// matchSongRef (path, judul+artis, durasi, nama berkas), jadi cadangan
// tetap berguna setelah pustaka dipindai ulang.
fun applyBackupV3(ctx:Context,prefs:SharedPreferences,doc:BackupDoc,base:Settings):Settings{
 val songs=loadSongs(ctx)
 fun song(r:SongRef):Song?=matchSongRef(r,songs)
 // Daftar putar
 runCatching{
  storePlaylists(prefs,doc.playlists.map{pl->
   Playlist(pl.name,pl.songs.mapNotNull{song(it)?.id?.toString()}.distinct())})
 }
 // Favorit: disamakan persis dengan isi cadangan.
 runCatching{
  val want=doc.favorites.mapNotNull{song(it)?.id}.toSet()
  val have=LibraryStore.favorites()
  (want-have).forEach{LibraryStore.setFavorite(it,true)}
  (have-want).forEach{LibraryStore.setFavorite(it,false)}
 }
 // Antrean: disimpan ke Room, dipakai lagi saat aplikasi dibuka berikutnya.
 doc.queue?.let{q->
  val list=q.songs.mapNotNull{song(it)}
  if(list.isNotEmpty())runCatching{
   LibraryStore.saveQueue(list,q.index.coerceIn(0,list.size-1),q.positionMs.coerceAtLeast(0L),false)}
 }
 // Lagu tersembunyi
 runCatching{
  LibraryStore.saveHidden(doc.hiddenSongs.mapNotNull{song(it)?.id?.toString()}.toSet())}
 // Jumlah putar
 if(doc.playCounts.isNotEmpty())runCatching{
  LibraryStore.setPlayCounts(doc.playCounts.mapNotNull{d->
   song(d.song)?.let{it.id to d.count}}.toMap())}
 // Folder kustom/terblokir
 if(doc.customFolders.isNotEmpty())
  prefs.edit().putStringSet("customFolders",doc.customFolders.toSet()).apply()
 if(doc.blockedFolders.isNotEmpty())
  prefs.edit().putStringSet("blockedFolders",doc.blockedFolders.toSet()).apply()
 // Override tag
 if(doc.tagOverrides.isNotEmpty())runCatching{
  val ov=JSONObject()
  doc.tagOverrides.forEach{d->song(d.song)?.let{ov.put(it.id.toString(),JSONObject(d.fields.toString()))}}
  prefs.edit().putString("tagOverrides",ov.toString()).apply()}
 // Pengaturan + preset EQ
 var out=(doc.settings?.sanitized()?:base)
 doc.eqPresets.firstOrNull()?.let{p->
  if(p.gains.isNotEmpty()){
   val bands=p.bands.let{if(it in listOf(10,15,31))it else 10}
   out=out.copy(eqBands=bands,eqGains=resample(p.gains,bands),preamp=p.preamp,
    presetName=p.name.ifBlank{out.presetName},autoEqOn=p.autoEq,eqOn=!p.autoEq)}
 }
 return out
}
@Composable fun BackupSection(ctx:Context,prefs:SharedPreferences,settings:Settings,
 onSettings:(Settings)->Unit,onImported:()->Unit,snackbar:SnackbarHostState){
 val scope=rememberCoroutineScope()
 var last by remember{mutableStateOf(prefs.getString("backupTerakhir","Belum pernah")!!)}
 val exportLauncher=rememberLauncherForActivityResult(
  ActivityResultContracts.CreateDocument("application/json")){uri->
  if(uri!=null)scope.launch{
   val ok=withContext(Dispatchers.IO){try{
    val songs=loadSongs(ctx);val byId=songs.associateBy{it.id.toString()}
    fun ref(sg:Song)=SongRef(sg.path,sg.title,sg.artist,sg.album,sg.duration)
    val overrides=runCatching{JSONObject(prefs.getString("tagOverrides","{}"))}.getOrDefault(JSONObject())
    val doc=BackupDoc(
     createdAt=java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX",java.util.Locale.US)
      .format(java.util.Date()),
     settings=settings,
     playlists=loadPlaylists(prefs).map{pl->PlaylistDoc(pl.name,
      pl.ids.mapNotNull{byId[it]}.map(::ref))},
     favorites=LibraryStore.favorites().sorted().mapNotNull{id->songs.firstOrNull{it.id==id}}.map(::ref),
     queue=LibraryStore.queueSnapshot()?.let{q->
      QueueDoc(q.ids.mapNotNull{byId[it.toString()]}.map(::ref),q.index,q.positionMs,settings.shuffle)},
     eqPresets=listOf(EqPresetDoc(settings.presetName,settings.eqBands,settings.eqGains,
      settings.preamp,settings.autoEqOn,if(settings.autoEqOn)"Preset" else "manual")),
     hiddenSongs=LibraryStore.hidden().mapNotNull{byId[it]}.map(::ref),
     customFolders=prefs.getStringSet("customFolders",emptySet())!!.toList(),
     blockedFolders=prefs.getStringSet("blockedFolders",emptySet())!!.toList(),
     playCounts=LibraryStore.playCounts().mapNotNull{(id,n)->
      songs.firstOrNull{it.id==id}?.let{PlayCountDoc(ref(it),n)}},
     tagOverrides=overrides.keys().asSequence().mapNotNull{id->
      val sg=byId[id]?:return@mapNotNull null
      val f=overrides.optJSONObject(id)?:return@mapNotNull null
      TagOverrideDoc(ref(sg),Json.parseToJsonElement(f.toString()).jsonObject)}.toList())
    ctx.contentResolver.openOutputStream(uri)?.use{it.write(BackupCodec.encode(doc).toByteArray())}!=null
   }catch(e:Exception){false}}
   if(ok){last=java.text.SimpleDateFormat("dd MMM yyyy HH:mm",java.util.Locale("id"))
     .format(java.util.Date());prefs.edit().putString("backupTerakhir",last).apply()}
   snackbar.showSnackbar(if(ok)"Backup diekspor" else "Ekspor gagal")}}
 val importLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  if(uri!=null)scope.launch{
   var imported:Settings?=null
   val ok=withContext(Dispatchers.IO){try{
    val text=ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
     ?:return@withContext false
    // Cadangan versi 3 dibaca kotlinx.serialization. Kalau bukan versi 3
    // (cadangan lama 1/2), pembaca lama di bawah yang mengurus.
    BackupCodec.decode(text)?.let{doc->
     imported=applyBackupV3(ctx,prefs,doc,settings)
     return@withContext true}
    // Atomik: parse & validasi SEMUA dulu, baru terapkan sekali.
    // Gagal di tengah = tidak ada yang berubah.
    val root=JSONObject(text)
    if(root.optString("app")!="mplayer")return@withContext false
    val version=root.optInt("version",0)
    if(version<1||version>2)return@withContext false
    val songs=loadSongs(ctx);val validIds=songs.map{it.id.toString()}.toSet()
    val newSettings=root.optJSONObject("settings")?.let{settingsFromJson(it,settings)}
    var newPlaylists:List<Playlist>?=null
    root.optJSONArray("playlists")?.let{pa->
     newPlaylists=(0 until pa.length()).map{i->val o=pa.getJSONObject(i)
      val refs=o.optJSONArray("songs");val ids=o.optJSONArray("ids")
      val resolved=mutableListOf<String>()
      if(refs!=null&&refs.length()>0){
       for(j in 0 until refs.length())
        matchSongRef(refs.getJSONObject(j),songs)?.let{resolved+=it.id.toString()}
      }else if(ids!=null){
       // Format lama: ID mentah, hanya yang masih ada di pustaka ini.
       for(j in 0 until ids.length())ids.optString(j).takeIf{it in validIds}?.let{resolved+=it}}
      Playlist(o.getString("name"),resolved.distinct())}}
    var newHidden:Set<String>?=null
    val hiddenRefs=root.optJSONArray("hiddenSongs")
    if(hiddenRefs!=null&&hiddenRefs.length()>0){
     newHidden=(0 until hiddenRefs.length()).mapNotNull{
      matchSongRef(hiddenRefs.getJSONObject(it),songs)?.id?.toString()}.toSet()
    }else root.optJSONArray("hidden")?.let{ha->
     newHidden=(0 until ha.length()).map{ha.getString(it)}.filter{it in validIds}.toSet()}
    fun strSet(key:String):Set<String>?=root.optJSONArray(key)?.let{a->
     (0 until a.length()).map{a.getString(it)}.toSet()}
    val newCustom=strSet("customFolders");val newBlocked=strSet("blockedFolders")
    var newPlayCounts:String?=null
    root.optJSONArray("playCounts")?.let{arr->
     val pc=JSONObject()
     for(i in 0 until arr.length()){val o=arr.getJSONObject(i)
      matchSongRef(o,songs)?.let{pc.put(it.id.toString(),o.optInt("count",0))}}
     newPlayCounts=pc.toString()}
    var newOverrides:String?=null
    root.optJSONArray("tagOverrides")?.let{arr->
     val ov=JSONObject()
     for(i in 0 until arr.length()){val o=arr.getJSONObject(i)
      val sg=matchSongRef(o,songs);val ovr=o.optJSONObject("override")
      if(sg!=null&&ovr!=null)ov.put(sg.id.toString(),ovr)}
     newOverrides=ov.toString()}
    // Semua lolos parse: terapkan.
    val ed=prefs.edit()
    newHidden?.let{ed.putStringSet("hidden",it)}
    newCustom?.let{ed.putStringSet("customFolders",it)}
    newBlocked?.let{ed.putStringSet("blockedFolders",it)}
    newPlayCounts?.let{ed.putString("playCounts",it)}
    newOverrides?.let{ed.putString("tagOverrides",it)}
    ed.apply()
    newPlaylists?.let{storePlaylists(prefs,it)}
    imported=newSettings
    true}catch(e:Exception){false}}
   if(ok){imported?.let{onSettings(it)};onImported()
    snackbar.showSnackbar("Backup diimpor")}
   else snackbar.showSnackbar("Impor gagal: berkas bukan backup Mplayer")}}
 GroupCard{
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Box(Modifier.weight(1f)){MenuRow(Icons.Outlined.Backup,"Cadangkan"){exportLauncher.launch("mplayer-backup.json")}}
  Box(Modifier.weight(1f)){MenuRow(Icons.Outlined.Restore,"Pulihkan"){
   importLauncher.launch(arrayOf("application/json","*/*"))}}}
  Row(Modifier.padding(vertical=10.dp)){
   Text("Terakhir",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
   Text(last,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
}
@Composable fun CacheSection(prefs:SharedPreferences,snackbar:SnackbarHostState,actions:Actions){
 val scope=rememberCoroutineScope()
 var tick by remember{mutableIntStateOf(0)}
 GroupCard{
  Row(Modifier.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
   Icon(Icons.Outlined.Storage,null,tint=Color(0xFF2FBF9B));Spacer(Modifier.width(14.dp))
   Text("Ukuran",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
   key(tick){Text("${CoverCache.map.size} sampul",
    color=MaterialTheme.colorScheme.onSurfaceVariant,fontWeight=FontWeight.SemiBold)}}
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Box(Modifier.weight(1f)){MenuRow(Icons.Outlined.DeleteSweep,"Bersihkan"){
   CoverCache.clear();tick++;scope.launch{snackbar.showSnackbar("Cache sampul dibersihkan")}}}
  Box(Modifier.weight(1f)){MenuRow(Icons.Outlined.Refresh,"Bangun ulang"){
   CoverCache.clear();tick++;actions.rescan()}}}}
}
// ---------- Mesin Aurora: Transisi, Efek, engine, Paket Audiofil ----------
@Composable fun FoldCard(title:String,summary:String,open:Boolean,enabled:Boolean=true,
 onToggle:()->Unit,content:@Composable ColumnScope.()->Unit){
 Column{
  HorizontalDivider(color=MaterialTheme.colorScheme.outline.copy(alpha=.5f))
  Row(Modifier.fillMaxWidth().noRippleClick(enabled=enabled){onToggle()}.padding(vertical=11.dp),
   verticalAlignment=Alignment.CenterVertically){
   Text(title,Modifier.weight(1f),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium,
    color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
   Text(summary,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.SemiBold,
    color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
   }
  if(open){content();Spacer(Modifier.height(10.dp))}}}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Aurora(ctx:Context,prefs:SharedPreferences,settings:Settings,
 onSettings:(Settings)->Unit,player:ExoPlayer,accent:Color,current:Song?,
 queue:List<Song>,currentIndex:Int){
 val haptics=LocalYumaHaptics.current
 val locked=settings.bitPerfect
 val dspOn=!locked
 var openFlow by remember{mutableStateOf(false)}
 var openEq by remember{mutableStateOf(false)}
 var openMix by remember{mutableStateOf(false)}
 var openBand by remember{mutableStateOf(false)}
 var openDevice by remember{mutableStateOf(false)}
 var openConv by remember{mutableStateOf(false)}
 var openReverb by remember{mutableStateOf(false)}
 var openRack by remember{mutableStateOf(false)}
 var devQuery by remember{mutableStateOf("")}
 // AutoEq online: indeks + preset diambil dari repo AutoEq saat dicari,
 // tidak ada database yang dibundel di APK.
 var openOnline by remember{mutableStateOf(false)}
 var onlineQuery by remember{mutableStateOf("")}
 var onlineResults by remember{mutableStateOf<List<AutoEqOnline.Entry>>(emptyList())}
 var onlineBusy by remember{mutableStateOf(false)}
 var onlineStatus by remember{mutableStateOf("")}
 var onlineRig by remember{mutableStateOf("")}
 val onlineScope=rememberCoroutineScope()
 val stages=listOf(settings.replayGain,settings.eqOn||settings.autoEqOn,settings.convName.isNotBlank(),
  settings.reverbPreset>=0,settings.limiter)
 var openRg by remember{mutableStateOf(false)}
 var signalTick by remember{mutableIntStateOf(0)}
 LaunchedEffect(openFlow,current?.id){
  while(openFlow){signalTick++;delay(1000)}
 }
 val fmt=remember(signalTick,current?.id){audioFormatOf(player)}
 val srcRate=fmt?.sampleRate?.takeIf{it>0}
 val srcRateText=if(srcRate==null)"—" else "%,d Hz".format(srcRate).replace(',', '.')
 val codecText=(fmt?.codecs?.substringBefore('.')?.uppercase()
  ?:fmt?.sampleMimeType?.substringAfter('/')?.uppercase()
  ?:current?.let{extOf(it).uppercase()}?:"—")
 val chanText=when(fmt?.channelCount){1->"Mono";2->"Stereo";null->"—";else->"${fmt.channelCount} kanal"}
 val brText=when{
  fmt!=null&&fmt.bitrate>0->"${fmt.bitrate/1000} kbps"
  current!=null&&bitrateKbps(current)>0->"±${bitrateKbps(current)} kbps"
  else->"—"}
 val rgDb=ReplayGainState.chosenDb(settings.rgMode)
 val rgFactor=ReplayGainState.factor(settings.replayGain,locked,settings.rgMode)
 val abBypass=AbBypassUi.holding;val dspAktif=if(abBypass)listOf("Bypass A/B (MEQ dilewati)")else if(Garam.active)listOfNotNull(
  if(settings.replayGain&&rgDb!=null)"Mreplay" else null,
  if(settings.autoEqOn)"Preset ${settings.presetName}" else if(settings.eqOn)"EQ manual" else null,
  if(settings.bass>0f)"Bass trim" else null,
  if(settings.virt>0f)"Stereo width" else null,
  if(settings.loudnessDb>0f)"Keras suara" else null,
  if(settings.reverbPreset>=0)"Hall convolver IR" else null,
  if(settings.compressor)"Compressor" else null,
  if(settings.limiter)"Limiter" else null)
 else listOfNotNull(
  if(settings.replayGain&&rgDb!=null)"Mreplay" else null,
  if(settings.autoEqOn)"Preset ${settings.presetName}" else if(settings.eqOn)"EQ manual" else null,
   
  if(settings.bass>0f)"Bass" else null,
  if(settings.virt>0f)"M lizer" else null,
  if(settings.loudnessDb>0f)"Keras suara" else null,
  if(settings.convName.isNotBlank())"Preset ruang: ${settings.convName}" else null,
  if(settings.reverbPreset>=0&&settings.convName.isBlank())"Reverb" else null,
  if(settings.limiter)"Pembatas puncak" else null,
  if(settings.automix)"Automix" else null)
 GroupCard{
    
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){SettingSwitch("Equalizer manual",settings.eqOn,dspOn&&!settings.engineTone){
    onSettings(settings.copy(eqOn=it,autoEqOn=if(it)false else settings.autoEqOn,engineTone=if(it)false else settings.engineTone))}
   };Box(Modifier.weight(1f)){SettingSwitch("Preset",settings.autoEqOn,dspOn){
    onSettings(settings.copy(autoEqOn=it,eqOn=if(it)false else settings.eqOn))}}}
Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){SettingSwitch("Mtone",settings.engineTone,dspOn&&!settings.eqOn){onSettings(settings.copy(engineTone=it,eqOn=if(it)false else settings.eqOn))}
 
};Box(Modifier.weight(1f)){SettingSwitch("DSP+",settings.garamEngine,Garam.available){onSettings(settings.copy(garamEngine=it))}}};Text(when{locked->"Bit-perfect: EQ dilewati";settings.autoEqOn->"Preset hidup · auto balance bening";settings.eqOn->"EQ manual · auto balance bening";else->"Auto balance bening · Preset tetap jalan"},color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=10.sp,maxLines=1)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){SettingSwitch("MEQ",settings.systemWide,true){onSettings(settings.copy(systemWide=it))}};Box(Modifier.weight(1f)){SettingSwitch("M Efek",settings.viper,Garam.available){onSettings(settings.copy(viper=it))}}};if(settings.systemWide){AllEqPanel(ctx,prefs,settings,accent,onSettings)}
   Text(when{
     !Garam.available->"Tidak tersedia di perangkat ini."
     Garam.active&&locked->"Aktif bit-perfect: ${Garam.streamInfo}."
     Garam.active->"Aktif: ${Garam.streamInfo}."
     settings.garamEngine&&Garam.unsupportedFormat->
      "DSP+: tidak mendukung format ini, memakai jalur biasa."
     settings.garamEngine&&Garam.lastError.isNotBlank()->"Gagal: ${Garam.lastError}."
     else->"Decode + DSP Rust mandiri."},
    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   if(Garam.active&&Garam.gainInfo.isNotBlank())Text("Gain: ${Garam.gainInfo}",
    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   
    
   
   
    
    
   if(settings.garamEngine)Text("Bass trim · M lizer lebar · Hall convolver",
    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   Text("Suasana Hall",fontWeight=FontWeight.SemiBold)
   val hall=when(settings.reverbPreset){
    PresetReverb.PRESET_SMALLROOM.toInt()->"Kecil"
    PresetReverb.PRESET_MEDIUMHALL.toInt()->"Sedang"
    PresetReverb.PRESET_LARGEHALL.toInt()->"Besar";else->"Mati"}
   SegmentedRow(listOf("Mati","Kecil","Sedang","Besar"),hall,dspOn){
    onSettings(settings.copy(reverbPreset=when(it){
     "Kecil"->PresetReverb.PRESET_SMALLROOM.toInt()
     "Sedang"->PresetReverb.PRESET_MEDIUMHALL.toInt()
     "Besar"->PresetReverb.PRESET_LARGEHALL.toInt();else->-1}))}
   YumaChipBar(Modifier.fillMaxWidth().padding(vertical=8.dp)){
    SimChip(selected=settings.compressor,enabled=dspOn,modifier=Modifier.weight(1f),
     onClick={val v=!settings.compressor
      onSettings(settings.copy(compressor=v,limiter=v))},
     label={Text("Pembatas puncak",style=MaterialTheme.typography.labelMedium,maxLines=1)})
    SimChip(selected=settings.reverbV3,enabled=dspOn,modifier=Modifier.weight(1f),
     onClick={val v=!settings.reverbV3
      onSettings(settings.copy(reverbV3=v,
       reverbPreset=if(v)PresetReverb.PRESET_MEDIUMROOM.toInt() else -1))},
     label={Text("Ruang Sedang",style=MaterialTheme.typography.labelMedium,maxLines=1)})
    SimChip(selected=settings.eqSystem,enabled=dspOn,modifier=Modifier.weight(1f),
     onClick={val v=!settings.eqSystem
      onSettings(settings.copy(eqSystem=v))
      if(v)try{ctx.startActivity(Intent(android.media.audiofx.AudioEffect
       .ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
       .putExtra(android.media.audiofx.AudioEffect.EXTRA_AUDIO_SESSION,player.audioSessionId)
       .putExtra(android.media.audiofx.AudioEffect.EXTRA_PACKAGE_NAME,ctx.packageName))}
       catch(e:Exception){}},
     label={Text("MEQ",style=MaterialTheme.typography.labelMedium,maxLines=1)})}
   Text("Kecepatan putar ${"%.2f".format(settings.dspSpeed).replace('.',',')}×",
    fontWeight=FontWeight.SemiBold)
   ThinSlider(settings.dspSpeed,{haptics.segmentTick();onSettings(settings.copy(dspSpeed=kotlin.math.round(it*20f)/20f))},accent,
    min=0.25f,max=4f,enabled=dspOn)
    //
  Spacer(Modifier.height(8.dp))
  // Alur sinyal (terlipat)
  FoldCard("Jalur Sinyal",if(abBypass)"Bypass A/B ditahan · MEQ dilewati"else if(locked)"DSP dilewati" else "$codecText · $srcRateText",openFlow,true,{openFlow=!openFlow}){
   Row(Modifier.fillMaxWidth().padding(bottom=12.dp),verticalAlignment=Alignment.CenterVertically){
    listOf(Triple("Sumber",srcRateText,true),
     Triple("Automix",if(Garam.active)"tidak di Mplay" else if(locked)"dilewati" else if(settings.automix)"aktif" else "mati",!locked&&!Garam.active),
     Triple("Efek",if(abBypass)"bypass A/B"else if(locked)"dilewati" else "aktif",!locked&&!abBypass),
     Triple("Keluaran","perangkat",true))
     .forEachIndexed{i,(name,sub,on)->
      if(i>0)Text("→",Modifier.padding(horizontal=3.dp),
       color=MaterialTheme.colorScheme.onSurfaceVariant,fontWeight=FontWeight.Bold)
      Column(Modifier.weight(1f).clip(ShapeControl)
       .background(if(on)accent.copy(alpha=.16f) else MaterialTheme.colorScheme.surfaceVariant)
       .padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally){
       Text(name,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.ExtraBold,
        color=if(on)accent else MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
       Text(sub,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)}}}
   Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){
     Text("Bit-perfect",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
     Text("Lewati semua DSP.",style=MaterialTheme.typography.bodySmall,
      color=MaterialTheme.colorScheme.onSurfaceVariant)}
    SimSwitch(settings.bitPerfect,{onSettings(settings.copy(bitPerfect=it))})}
   if(locked)Text("Bit-perfect aktif, DSP terkunci.",
    Modifier.padding(bottom=12.dp),style=MaterialTheme.typography.bodySmall,color=accent)
   // Detail jalur: semua dari format trek aktif + AudioManager, bukan karangan.
   listOf(
    "Lagu" to (current?.title?:"tidak ada lagu aktif"),
    "Codec sumber" to codecText,
    "Sample rate sumber" to srcRateText,
    "Kanal" to chanText,
    "Bitrate" to brText,
    "Decoder" to if(Garam.active)"DSP+" else "Mplay",
    "Mreplay" to when{
     locked->"dilewati"
     !settings.replayGain->"mati"
     rgDb==null->"tag tidak ada di lagu ini, gain 0,0 dB"
     else->"${if(settings.rgMode=="album")"Album" else "Track"} ${signedDb(rgDb)} dB dari tag"+
      if(rgDb>0)"" else ""},
    "DSP aktif" to if(abBypass)"bypass A/B, MEQ dilewati"else if(locked)"tidak ada, semua dilewati"
     else if(dspAktif.isEmpty())"tidak ada" else dspAktif.joinToString(", "),
    "Volume player" to if(Garam.active)"Mplay 100% · cermin Mplay 0%" else "${(player.volume*100).roundToInt()}%",
    "Keluaran" to outputDeviceName(ctx),
    "Sample rate keluaran" to if(Garam.active)Garam.streamInfo.substringAfter("stream ","AAudio") else outputSampleRate(ctx),
    "Bit-perfect" to if(locked)"aktif, DSP dilewati"+if(Garam.active)"" else ""
     else "mati"
   ).forEach{(label,value)->
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),
     verticalAlignment=Alignment.CenterVertically){
     Text(label,Modifier.width(138.dp),style=MaterialTheme.typography.bodySmall,
      color=MaterialTheme.colorScheme.onSurfaceVariant)
     Text(value,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.SemiBold,
      maxLines=2,overflow=TextOverflow.Ellipsis)}}
   Spacer(Modifier.height(6.dp))}
  // EQ dan efek Mplay (terlipat)
  FoldCard("EQ dan efek Mplay",when{abBypass->"Bypass A/B ditahan · EQ/efek dilewati";settings.autoEqOn->"Preset: ${settings.presetName}";settings.eqOn->"Manual: ${settings.presetName}";else->"EQ mati"},openEq,dspOn,{openEq=!openEq}){
   FlowRow(Modifier.clip(RoundedCornerShape(24.dp))
    .glassBg(RoundedCornerShape(24.dp),useHaze=false,subtle=true)
    .padding(8.dp),
    horizontalArrangement=Arrangement.spacedBy(8.dp),
    verticalArrangement=Arrangement.spacedBy(8.dp)){
    eqPresets.forEach{(name,anchors)->
     SimChip(selected=settings.eqOn&&settings.presetName==name,enabled=dspOn,
      onClick={onSettings(settings.copy(presetName=name,
       eqGains=resample(anchors,settings.eqBands),eqOn=true,autoEqOn=false))},label={Text(name)})}}
   Spacer(Modifier.height(10.dp))
   androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(92.dp)
    .clip(ShapeControl).glassBg(ShapeControl,useHaze=false,subtle=true)){
    val gains=resample(settings.eqGains,48)
    val path=androidx.compose.ui.graphics.Path()
    gains.forEachIndexed{i,g->
     val x=size.width*i/(gains.size-1);val y=size.height/2-(g/12f)*(size.height/2-10.dp.toPx())
     if(i==0)path.moveTo(x,y) else path.lineTo(x,y)}
    drawLine(Color.White.copy(alpha=.22f),androidx.compose.ui.geometry.Offset(0f,size.height/2),
     androidx.compose.ui.geometry.Offset(size.width,size.height/2),1.5f)
    drawPath(path,accent,style=androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))}
   Spacer(Modifier.height(8.dp))
    
   Text("Titik kurva EQ",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   Spacer(Modifier.height(10.dp))
   SegmentedRow(listOf("10 titik","15 titik","31 titik"),"${settings.eqBands} titik",dspOn){
    val n=it.filter{c->c.isDigit()}.toInt()
    onSettings(settings.copy(eqBands=n,eqGains=resample(settings.eqGains,n)))}
   Spacer(Modifier.height(12.dp))}
  FoldCard("Band EQ","${settings.eqBands} titik kurva",openBand,dspOn,{openBand=!openBand}){
   val labels=eqFreqLabels[settings.eqBands]?:eqFreqLabels[10]!!
   for(i in 0 until settings.eqBands){
    val gain=settings.eqGains.getOrElse(i){0f}
    Row(verticalAlignment=Alignment.CenterVertically){
     Text(labels.getOrElse(i){""},Modifier.width(72.dp),style=MaterialTheme.typography.labelMedium,
      color=MaterialTheme.colorScheme.onSurfaceVariant)
     Slider(value=gain,onValueChange={v->haptics.segmentTick();
       val g=settings.eqGains.toMutableList();while(g.size<settings.eqBands)g.add(0f);g[i]=v
       onSettings(settings.copy(eqGains=g,presetName="Kustom",eqOn=true,autoEqOn=false))},
      valueRange=-12f..12f,steps=47,enabled=dspOn,modifier=Modifier.weight(1f),
      colors=SliderDefaults.colors(thumbColor=accent,activeTrackColor=accent,inactiveTrackColor=accent.copy(alpha=.22f)))
     Text("${signedDb(gain)} dB",Modifier.width(62.dp),style=MaterialTheme.typography.labelMedium)}}}
  FoldCard("Preset perangkat",
   if(settings.autoEqOn)settings.presetName else "Preset mati",
   openDevice,dspOn,{openDevice=!openDevice}){
   SimTextField(devQuery,{devQuery=it},Modifier.fillMaxWidth(),
    label={Text("Cari perangkat…")},singleLine=true,enabled=dspOn)
   Text("736 preset",Modifier.padding(vertical=8.dp),style=MaterialTheme.typography.labelMedium,
    color=MaterialTheme.colorScheme.onSurfaceVariant)
   devicePresets.filter{(it.first+" "+it.second).contains(devQuery,true)}
    .forEach{(name,type,preamp,anchors)->
     RadioRow(name,settings.autoEqOn&&settings.presetName==name,"$type · Preset · preamp ${signedDb(preamp)} dB"){
      if(dspOn)onSettings(settings.copy(presetName=name,preamp=preamp,
       eqGains=resample(anchors,settings.eqBands),eqOn=false,autoEqOn=true))}}}
  FoldCard("Preset online",
   when{onlineBusy->"mencari…";settings.autoEqOn&&onlineRig.isNotBlank()->settings.presetName
    else->"database AutoEq"},openOnline,dspOn,{openOnline=!openOnline}){
   SimTextField(onlineQuery,{onlineQuery=it},Modifier.fillMaxWidth(),
    label={Text("Cari headphone…")},singleLine=true,enabled=dspOn&&!onlineBusy)
   Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically){
    Button(onClick={haptics.click();onlineBusy=true;onlineStatus="Mengambil indeks AutoEq…"
      val q=onlineQuery
      onlineScope.launch{
       val res=withContext(Dispatchers.IO){runCatching{AutoEqOnline.search(ctx,q)}.getOrNull()}
       onlineBusy=false
       onlineResults=res?:emptyList()
       onlineStatus=when{res==null->"Tidak bisa menghubungi AutoEq. Coba lagi."
        res.isEmpty()->"Tidak ada model yang cocok."
        else->"${res.size} model ditemukan."}}},
     enabled=dspOn&&!onlineBusy&&onlineQuery.trim().length>=2,shape=ShapePill,
     modifier=Modifier.height(44.dp)){Text("Cari di AutoEq")}
    Spacer(Modifier.weight(1f))
    if(onlineBusy)CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp,color=accent)}
   if(onlineStatus.isNotBlank())Text(onlineStatus,Modifier.padding(top=8.dp),
    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   onlineResults.forEach{e->
    RadioRow(e.name,settings.autoEqOn&&settings.presetName==e.name,
     "${e.rig} · ${e.rigDetail} · AutoEq"){
     if(!dspOn)return@RadioRow
     haptics.click();onlineBusy=true;onlineStatus="Mengunduh ${e.name}…"
     onlineScope.launch{
      val preset=withContext(Dispatchers.IO){runCatching{AutoEqOnline.preset(e)}.getOrNull()}
      onlineBusy=false
      if(preset==null){onlineStatus="Preset ${e.name} tidak bisa diunduh.";return@launch}
      onSettings(settings.copy(presetName=preset.name,preamp=preset.preampDb,
       eqGains=AutoEqOnline.gains(preset,settings.eqBands),eqOn=false,autoEqOn=true))
      onlineRig="${preset.rig} ${preset.rigDetail}"
      onlineStatus="Aktif: ${preset.name} · ${preset.filters.size} filter · " +
       "preamp ${signedDb(preset.preampDb)} dB · pengukuran ${preset.rig} ${preset.rigDetail}"}}}
   if(onlineResults.isEmpty()&&!onlineBusy)
    Text("Model diambil dari database AutoEq saat dicari, tidak disimpan di aplikasi.",
     Modifier.padding(top=8.dp),style=MaterialTheme.typography.labelMedium,
     color=MaterialTheme.colorScheme.onSurfaceVariant)
   Text("Sumber preset: Ferrdo-id (MIT). Atribusi pengukuran " +
    "mengikuti folder hasil AutoEq; kurva diterapkan ke EQ parametrik yang sudah ada.",
    Modifier.padding(top=10.dp),style=MaterialTheme.typography.labelSmall,
    color=MaterialTheme.colorScheme.onSurfaceVariant)}
  FoldCard("Rak pemrosesan",if(abBypass)"bypass A/B ditahan"else"${stages.count{it}} dari 5 aktif",openRack,dspOn,{openRack=!openRack}){
   Text("Berurutan dari atas.",style=MaterialTheme.typography.labelMedium,
    color=MaterialTheme.colorScheme.onSurfaceVariant)
   val rows=listOf(
    Triple("Mreplay","samakan keras antarlagu",settings.replayGain),
    Triple("EQ / Preset",if(settings.autoEqOn)"Preset ${settings.presetName}" else "kurva manual dan preamp",settings.eqOn||settings.autoEqOn),
    Triple("Preset Ruang","preset reverb bawaan Android",settings.convName.isNotBlank()),
    Triple("Reverb","gema ruang buatan",settings.reverbPreset>=0),
    Triple("Pembatas Puncak","gain diturunkan otomatis",settings.limiter))
   // Rak 3 baris: 2 tahap per baris
   rows.chunked(2).forEachIndexed{ri,pair->
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp),
     horizontalArrangement=Arrangement.spacedBy(10.dp)){
     pair.forEachIndexed{ci,(name,desc,on)->
      val i=ri*2+ci
      Column(Modifier.weight(1f)){
       Row(verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(24.dp).clip(CircleShape).background(accent.copy(alpha=.18f)),
         contentAlignment=Alignment.Center){
         Text("${i+1}",fontWeight=FontWeight.ExtraBold,color=accent,style=MaterialTheme.typography.labelMedium)}
        Spacer(Modifier.width(8.dp))
        Text(name,Modifier.weight(1f),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.bodyMedium,
         maxLines=1,overflow=TextOverflow.Ellipsis)
        SimSwitch(on,{v->onSettings(when(i){
         0->settings.copy(replayGain=v)
         1->if(v)settings.copy(eqOn=true,autoEqOn=false) else settings.copy(eqOn=false,autoEqOn=false)
         2->if(v)settings.copy(convName="Ruang dengar",
           reverbPreset=PresetReverb.PRESET_MEDIUMROOM.toInt())
          else settings.copy(convName="")
         3->settings.copy(reverbPreset=if(v)PresetReverb.PRESET_MEDIUMHALL.toInt() else -1)
         else->settings.copy(limiter=v,compressor=v)})},dspOn)}
       Text(desc,Modifier.padding(start=32.dp,top=2.dp),style=MaterialTheme.typography.labelSmall,
        color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,
        overflow=TextOverflow.Ellipsis)}}
     if(pair.size==1)Spacer(Modifier.weight(1f))}}}
  FoldCard("Mreplay",
   when{locked->"dilewati";!settings.replayGain->"mati"
    rgDb==null->"tag tidak ada";else->"${signedDb(rgDb)} dB"},
   openRg,dspOn,{openRg=!openRg}){
   SettingSwitch("Mreplay dari tag lagu",settings.replayGain,dspOn){
    onSettings(settings.copy(replayGain=it))}
   Text("Mode",fontWeight=FontWeight.SemiBold)
   SegmentedRow(listOf("Track","Album"),
    if(settings.rgMode=="album")"Album" else "Track",dspOn){
    onSettings(settings.copy(rgMode=if(it=="Album")"album" else "track"))}
   Text(when{
     current==null->"Putar lagu dulu, tag Mreplay-nya dibaca dari file."
     ReplayGainState.tag==null->
      "Lagu ini tidak punya tag REPLAYGAIN/R128, gain diterapkan 0,0 dB. "+
      "Tidak ada loudness rata yang ditambahkan."
     else->"Tag lagu ini: track ${ReplayGainState.tag?.trackDb?.let{signedDb(it)+" dB"}?:"—"}"+
      ", album ${ReplayGainState.tag?.albumDb?.let{signedDb(it)+" dB"}?:"—"}."+
      if(rgDb!=null&&rgDb>0)" Gain positif dibatasi volume player maksimum."
      else ""},
    Modifier.padding(vertical=8.dp),style=MaterialTheme.typography.bodySmall,
    color=MaterialTheme.colorScheme.onSurfaceVariant)
   Text("Faktor volume: ${"%.2f".format(rgFactor).replace('.',',')}×",
    style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.SemiBold,color=accent)}
  FoldCard("Preset Ruang (Reverb)",if(settings.convName.isNotBlank())settings.convName else "mati",
   openConv,dspOn,{openConv=!openConv}){
   // Konvolusi 2 baris: 2 pilihan per baris
   listOf(Triple("Ruang studio","preset ruangan kecil","kecil"),
    Triple("Ruang dengar","preset ruangan sedang","sedang"),
    Triple("Aula konser","preset aula besar","besar"),
    Triple("Panggung live","preset aula sedang","sedang-besar")).chunked(2)
    .forEach{pair->
     Row(Modifier.fillMaxWidth().padding(vertical=4.dp),
      horizontalArrangement=Arrangement.spacedBy(8.dp)){
      pair.forEach{(name,desc,detik)->
       val active=settings.convName==name
       Column(Modifier.weight(1f).clip(ShapeControl)
        .then(if(active)Modifier.background(accent.copy(alpha=.18f))
         else Modifier.glassBg(ShapeControl,useHaze=false,subtle=true))
        .border(1.dp,if(active)accent else Color.Transparent,ShapeControl)
        .noRippleClick(enabled=dspOn){onSettings(settings.copy(convName=name,
         reverbPreset=when(name){
          "Ruang studio"->PresetReverb.PRESET_SMALLROOM.toInt()
          "Ruang dengar"->PresetReverb.PRESET_MEDIUMROOM.toInt()
          "Aula konser"->PresetReverb.PRESET_LARGEHALL.toInt()
          else->PresetReverb.PRESET_MEDIUMHALL.toInt()}))}
        .padding(horizontal=10.dp,vertical=9.dp)){
        Text(name,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.bodyMedium,maxLines=1,
         overflow=TextOverflow.Ellipsis,
         color=if(active)accent else MaterialTheme.colorScheme.onSurface)
        Text("$desc · $detik",style=MaterialTheme.typography.labelSmall,maxLines=1,
         overflow=TextOverflow.Ellipsis,
         color=MaterialTheme.colorScheme.onSurfaceVariant)}}}}
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("Campuran reverb",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
    Text("${settings.convMix.toInt()}%",fontWeight=FontWeight.Bold,color=accent)}
   Slider(settings.convMix,{haptics.segmentTick();onSettings(settings.copy(convMix=it))},
    valueRange=0f..100f,steps=19,enabled=dspOn&&settings.convName.isNotBlank(),
    colors=SliderDefaults.colors(thumbColor=accent,activeTrackColor=accent,inactiveTrackColor=accent.copy(alpha=.22f)))}
  FoldCard("Reverb",
   if(settings.reverbPreset>=0)"${"%.1f".format(settings.revTime).replace('.',',')} detik" else "mati",
   openReverb,dspOn,{openReverb=!openReverb}){
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("Ukuran ruang",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
    Text("${settings.revSize.toInt()}%",fontWeight=FontWeight.Bold,color=accent)}
   Slider(settings.revSize,{v->haptics.segmentTick();onSettings(settings.copy(revSize=v,
     reverbPreset=if(v<35)PresetReverb.PRESET_SMALLROOM.toInt()
      else if(v<70)PresetReverb.PRESET_MEDIUMHALL.toInt()
      else PresetReverb.PRESET_LARGEHALL.toInt()))},
    valueRange=10f..100f,steps=17,enabled=dspOn,
    colors=SliderDefaults.colors(thumbColor=accent,activeTrackColor=accent,inactiveTrackColor=accent.copy(alpha=.22f)))
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("Waktu dengung",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
    Text("${"%.1f".format(settings.revTime).replace('.',',')} detik",
     fontWeight=FontWeight.Bold,color=accent)}
   Slider(settings.revTime,{haptics.segmentTick();onSettings(settings.copy(revTime=it,
     reverbPreset=when{it<1f->PresetReverb.PRESET_SMALLROOM.toInt()
      it<2f->PresetReverb.PRESET_MEDIUMROOM.toInt()
      it<3.5f->PresetReverb.PRESET_MEDIUMHALL.toInt()
      else->PresetReverb.PRESET_LARGEHALL.toInt()}))},
    valueRange=0.5f..5f,steps=44,enabled=dspOn,
    colors=SliderDefaults.colors(thumbColor=accent,activeTrackColor=accent,inactiveTrackColor=accent.copy(alpha=.22f)))}
  // Automix Sora (terlipat)
  FoldCard("M Mix Ferrdo-id","${settings.crossfadeSec.toInt()} detik",openMix,dspOn,{openMix=!openMix}){
   val next=queue.getOrNull(currentIndex+1)
   Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
    listOf("Sedang diputar" to current,"Berikutnya" to next).forEach{(label,song)->
     Column(Modifier.weight(1f).clip(ShapeControl)
      .glassBg(ShapeControl,useHaze=false,subtle=true).padding(12.dp)){
      Text(label,style=MaterialTheme.typography.labelSmall,fontWeight=FontWeight.Bold,
       color=MaterialTheme.colorScheme.onSurfaceVariant)
      Text(song?.title?:"—",fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
      Text(song?.artist?:"",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,
       maxLines=1,overflow=TextOverflow.Ellipsis)}}}
   Spacer(Modifier.height(10.dp))
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("Durasi crossfade",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
    Text("${settings.crossfadeSec.toInt()} detik",fontWeight=FontWeight.Bold,color=accent)}
   Slider(settings.crossfadeSec,{haptics.segmentTick();onSettings(settings.copy(crossfadeSec=it))},
    valueRange=2f..12f,steps=9,enabled=dspOn&&settings.automix,
    colors=SliderDefaults.colors(thumbColor=accent,activeTrackColor=accent,inactiveTrackColor=accent.copy(alpha=.22f)))
   Row(Modifier.fillMaxWidth().padding(bottom=12.dp)){
    Text("Akhir lagu ini",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.weight(1f))
    Text("Tumpang tindih ${settings.crossfadeSec.toInt()} detik",style=MaterialTheme.typography.labelMedium,
     fontWeight=FontWeight.Bold,color=accent)
    Spacer(Modifier.weight(1f))
    Text("Awal lagu berikut",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
 }
 Spacer(Modifier.height(16.dp))
 GroupCard{
   Text("Transisi",Modifier.padding(top=10.dp,bottom=2.dp),style=MaterialTheme.typography.titleSmall,
    fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurfaceVariant)
   SettingSwitch("Transisi cerdas",settings.automix,dspOn){onSettings(settings.copy(automix=it))}
   SettingSwitch("Pemutaran Tanpa Jeda",settings.gapless,dspOn){onSettings(settings.copy(gapless=it))}
   SettingSwitch("Fade",settings.fade,dspOn){onSettings(settings.copy(fade=it))}
 }
}
val devicePresets=listOf(
 listOf("Sony WH-1000XM5","headphone nirkabel",-5f,listOf(3f,2f,0f,1f,2f)),
 listOf("Sennheiser HD 600","headphone terbuka",-3f,listOf(4f,1f,0f,2f,1f)),
 listOf("Beyerdynamic DT 770 Pro","headphone tertutup",-4f,listOf(2f,0f,-2f,1f,-3f)),
 listOf("Audio-Technica ATH-M50x","headphone tertutup",-4.5f,listOf(1f,0f,1f,0f,-2f)),
 listOf("AKG K371","headphone tertutup",-3.5f,listOf(2f,1f,0f,2f,2f)),
 listOf("Hifiman Sundara","planar terbuka",-5.5f,listOf(5f,2f,1f,0f,2f)),
 listOf("Apple AirPods Pro 2","TWS",-3f,listOf(2f,1f,0f,2f,1f)),
 listOf("Samsung Galaxy Buds2 Pro","TWS",-2.5f,listOf(1f,0f,1f,1f,0f)),
 listOf("Moondrop Aria","IEM",-4f,listOf(3f,1f,0f,2f,3f)),
 listOf("Truthear Zero","IEM",-3f,listOf(2f,1f,1f,1f,2f)),
 listOf("Fiio FH3","IEM",-4.5f,listOf(4f,2f,0f,1f,1f)),
 listOf("KZ ZSN Pro X","IEM",-5f,listOf(3f,0f,-1f,0f,-4f))
).map{Quad(it[0] as String,it[1] as String,it[2] as Float,it[3] as List<Float>)}
data class Quad(val first:String,val second:String,val third:Float,val fourth:List<Float>)
val devicePresetNames=devicePresets.map{it.first}.toSet()
fun signedDb(v:Float)="${if(v>0)"+" else ""}${"%.1f".format(v).replace('.',',')}"
