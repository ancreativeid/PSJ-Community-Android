@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.psj.community
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.UserAccount
import com.psj.community.data.model.PSJMemberProfile
import com.psj.community.data.repository.MemberRepository
import com.psj.community.data.remote.CloudinaryUploader
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
private const val DB="https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
private const val ADMIN="UeCyjzZDMfee8abpngslBfnwRev2"
private val Pink=Color(0xFFE6005C);private val Bg=Color(0xFFFFF4F7);private val Ink=Color(0xFF262129);private val Muted=Color(0xFF625B65)
private data class Entry(val id:String="",val category:String="",val type:String="",val amount:Long=0L,val date:String="",val note:String="",val createdAt:Long=0L,val createdBy:String="",val publicTransactionId:String="",val memberId:String="",val memberName:String="",val proofUrl:String="")
private fun rp(n:Long)=NumberFormat.getCurrencyInstance(Locale("id","ID")).format(n).replace(",00","")
private class Repo{
 private val root=FirebaseDatabase.getInstance(DB).reference
 suspend fun load():List<Entry>{val s=root.child("kasbon_pribadi/transactions").get().await();return s.children.mapNotNull{c->val k=c.key?:return@mapNotNull null;c.getValue(Entry::class.java)?.copy(id=k)}.sortedByDescending{it.createdAt}}
 suspend fun balance(c:String):Long{val s=root.child("kas/$c/transactions").get().await();var i=0L;var o=0L;s.children.forEach{r->val t=r.child("type").getValue(String::class.java);val a=r.child("amount").getValue(Long::class.java)?:r.child("amount").getValue(Double::class.java)?.toLong()?:0L;if(t=="PEMASUKAN")i+=a else if(t=="PENGELUARAN")o+=a};return i-o}
 suspend fun upload(r:android.content.ContentResolver,u:Uri)=CloudinaryUploader.uploadImage(r,u)
 suspend fun save(old:Entry?,cat:String,type:String,amt:Long,date:String,note:String,m:PSJMemberProfile,proof:String,uid:String,all:List<Entry>){
  require(amt>0){"Nominal harus lebih dari Rp0."}
  val other=all.filter{it.memberId==m.id&&it.id!=old?.id};val loan=other.filter{it.type=="PINJAMAN"}.sumOf{it.amount};val paid=other.filter{it.type=="PEMBAYARAN"}.sumOf{it.amount}
  if(type=="PEMBAYARAN"){val left=(loan-paid).coerceAtLeast(0);require(left>0){"Anggota tidak memiliki sisa pinjaman."};require(amt<=left){"Pembayaran melebihi sisa pinjaman "+rp(left)}}
  if(type=="PINJAMAN"){val b=balance(cat);val prev=if(old?.type=="PINJAMAN"&&old.category==cat)old.amount else 0L;require(amt<=b+prev){"Saldo kas tidak mencukupi: "+rp(b+prev)}}
  val pr=if(old==null)root.child("kasbon_pribadi/transactions").push() else root.child("kasbon_pribadi/transactions").child(old.id);val id=pr.key?:error("ID privat gagal.")
  val pub=old?.publicTransactionId?.takeIf{it.isNotBlank()}?:root.child("kas/$cat/transactions").push().key?:error("ID kas gagal.")
  val now=old?.createdAt?.takeIf{it>0}?:System.currentTimeMillis()
  val row=Entry(id,cat,type,amt,date,note,now,old?.createdBy?.ifBlank{uid}?:uid,pub,m.id,m.name,proof)
  val pubrow=mapOf("id" to pub,"category" to cat,"type" to if(type=="PINJAMAN")"PENGELUARAN" else "PEMASUKAN","amount" to amt,"date" to date,"note" to if(type=="PINJAMAN")"Pengeluaran kas" else "Pemasukan kas","proofUrl" to "","proofPath" to "","createdAt" to now,"createdBy" to uid,"source" to "INTERNAL","payerId" to "","payerName" to "")
  val changes=mutableMapOf<String,Any?>();if(old!=null&&old.category!=cat)changes["kas/${old.category}/transactions/$pub"]=null
  changes["kas/$cat/transactions/$pub"]=pubrow;changes["kasbon_pribadi/transactions/$id"]=row;root.updateChildren(changes).await()
 }
 suspend fun delete(e:Entry,all:List<Entry>){if(e.type=="PINJAMAN"){val paid=all.filter{it.memberId==e.memberId&&it.type=="PEMBAYARAN"}.sumOf{it.amount};val other=all.filter{it.memberId==e.memberId&&it.type=="PINJAMAN"&&it.id!=e.id}.sumOf{it.amount};require(paid<=other){"Masih ada pembayaran terkait. Sesuaikan pembayaran sebelum menghapus pinjaman."}};root.updateChildren(mapOf("kasbon_pribadi/transactions/${e.id}" to null,"kas/${e.category}/transactions/${e.publicTransactionId}" to null)).await()}
}
@Composable fun DanaInternalPSJScreen(account:UserAccount,onBack:()->Unit){
 val uid=FirebaseAuth.getInstance().currentUser?.uid.orEmpty();if(!(uid==ADMIN&&account.memberId=="PSJ-006"&&account.role=="admin"&&account.status=="active")){LaunchedEffect(Unit){onBack()};return}
 val ctx=LocalContext.current;val scope=rememberCoroutineScope();val repo=remember{Repo()};val mr=remember{MemberRepository()};val cats=listOf("bulanan" to "Bulanan","anniversary" to "Anniversary","solidaritas" to "Solidaritas")
 var cat by remember{mutableStateOf("bulanan")};var rows by remember{mutableStateOf(listOf<Entry>())};var members by remember{mutableStateOf(listOf<PSJMemberProfile>())};var loading by remember{mutableStateOf(true)};var error by remember{mutableStateOf("")};var editor by remember{mutableStateOf(false)};var old by remember{mutableStateOf<Entry?>(null)};var removing by remember{mutableStateOf<Entry?>(null)};var proofUri by remember{mutableStateOf<Uri?>(null)};var saving by remember{mutableStateOf(false)}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){proofUri=it}
 fun refresh(){scope.launch{loading=true;try{rows=repo.load();mr.getActiveMembers().onSuccess{members=it}.onFailure{error=it.localizedMessage?:"Gagal memuat anggota"}}catch(e:Exception){error=e.localizedMessage?:"Gagal memuat"}finally{loading=false}}}
 LaunchedEffect(Unit){refresh()}
 val list=rows.filter{it.category==cat};val loan=list.filter{it.type=="PINJAMAN"}.sumOf{it.amount};val paid=list.filter{it.type=="PEMBAYARAN"}.sumOf{it.amount}
 Column(Modifier.fillMaxSize().background(Bg)){
  Row(Modifier.fillMaxWidth().background(Pink).padding(14.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("DANA INTERNAL PSJ",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold);Text("Catatan privat pinjaman anggota",color=Color.White,fontSize=11.sp)};TextButton(onClick=onBack){Text("KEMBALI",color=Color.White)}}
  Column(Modifier.weight(1f).padding(12.dp)){
   Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){cats.forEach{(k,n)->FilterChip(cat==k,{cat=k},{Text(n)})}}
   Card(Modifier.fillMaxWidth().padding(top=8.dp),colors=CardDefaults.cardColors(containerColor=Color.White)){Column(Modifier.padding(14.dp)){Text("SISA PINJAMAN",color=Muted);Text(rp((loan-paid).coerceAtLeast(0)),color=Pink,fontSize=25.sp,fontWeight=FontWeight.ExtraBold);Text("Pinjaman ${rp(loan)} • Dibayar ${rp(paid)}",color=Muted,fontSize=12.sp)}}
   Button(onClick={old=null;proofUri=null;editor=true},Modifier.fillMaxWidth().padding(top=8.dp),colors=ButtonDefaults.buttonColors(containerColor=Pink)){Text("+ CATAT PINJAMAN / PEMBAYARAN")}
   Text("STATUS PINJAMAN ANGGOTA",Modifier.padding(top=10.dp),fontWeight=FontWeight.Bold,color=Ink)
   LazyColumn(Modifier.heightIn(max=200.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){items(members, key = { it.id }){m->val mine=rows.filter{it.memberId==m.id};val b=mine.filter{it.type=="PINJAMAN"}.sumOf{it.amount};val p=mine.filter{it.type=="PEMBAYARAN"}.sumOf{it.amount};val left=(b-p).coerceAtLeast(0);Card(colors=CardDefaults.cardColors(containerColor=Color.White)){Row(Modifier.fillMaxWidth().padding(9.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("${m.id} • ${m.name}",fontWeight=FontWeight.Bold,color=Ink,fontSize=13.sp);Text("Pinjaman ${rp(b)} | Dibayar ${rp(p)}",color=Muted,fontSize=10.sp)};Column(horizontalAlignment=Alignment.End){Text(if(left==0L)"LUNAS" else "BELUM LUNAS",color=if(left==0L)Color(0xFF167044) else Color.Red,fontWeight=FontWeight.Bold,fontSize=10.sp);Text(rp(left),fontWeight=FontWeight.Bold,color=Ink)}}}}}
   Text("RIWAYAT TRANSAKSI PRIVAT",Modifier.padding(top=10.dp),fontWeight=FontWeight.Bold,color=Ink);if(loading)CircularProgressIndicator();if(error.isNotBlank())Text(error,color=Color.Red,fontSize=12.sp)
   LazyColumn(verticalArrangement=Arrangement.spacedBy(6.dp)){items(list, key = { it.id }){e->Card(colors=CardDefaults.cardColors(containerColor=Color.White)){Column(Modifier.padding(10.dp)){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(e.type,fontWeight=FontWeight.Bold,color=if(e.type=="PINJAMAN")Color.Red else Color(0xFF167044));Text(rp(e.amount),fontWeight=FontWeight.Bold)};Text("${e.memberId} • ${e.memberName}",fontWeight=FontWeight.SemiBold);Text(e.date,color=Muted,fontSize=11.sp);if(e.note.isNotBlank())Text(e.note);if(e.proofUrl.isNotBlank())TextButton(onClick={runCatching{ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse(e.proofUrl)))}}){Text("Lihat bukti foto")};Row{TextButton(onClick={old=e;proofUri=null;editor=true}){Text("Edit",color=Pink)};TextButton(onClick={removing=e}){Text("Hapus",color=Color.Red)}}}}}}
  }
 }
 if(editor){val original=old;var type by remember(original?.id){mutableStateOf(original?.type?:"PINJAMAN")};var memberId by remember(original?.id){mutableStateOf(original?.memberId.orEmpty())};var amount by remember(original?.id){mutableStateOf(original?.amount?.toString().orEmpty())};var date by remember(original?.id){mutableStateOf(original?.date?:SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date()))};var note by remember(original?.id){mutableStateOf(original?.note.orEmpty())};var msg by remember(original?.id){mutableStateOf("")};var expanded by remember{mutableStateOf(false)};val member=members.firstOrNull{it.id==memberId}
  AlertDialog(onDismissRequest={if(!saving)editor=false},title={Text(if(original==null)"Catat Transaksi" else "Edit Transaksi",color=Pink)},text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
   Row{FilterChip(type=="PINJAMAN",{type="PINJAMAN"},{Text("Pinjaman")});FilterChip(type=="PEMBAYARAN",{type="PEMBAYARAN"},{Text("Pembayaran")})}
   ExposedDropdownMenuBox(expanded,{expanded=!expanded}){OutlinedTextField(if(member==null)"Pilih anggota" else "${member.id} • ${member.name}",{},readOnly=true,label={Text("Nama anggota")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},modifier=Modifier.menuAnchor().fillMaxWidth());ExposedDropdownMenu(expanded,{expanded=false}){members.forEach{m->DropdownMenuItem(text={Text("${m.id} • ${m.name}")},onClick={memberId=m.id;expanded=false})}}}
   OutlinedTextField(amount,{amount=it.filter(Char::isDigit)},label={Text("Nominal Rp")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
   OutlinedTextField(date,{date=it},label={Text("Tanggal YYYY-MM-DD")},singleLine=true);OutlinedTextField(note,{note=it},label={Text("Keterangan internal")})
   OutlinedButton(onClick={picker.launch("image/*")},Modifier.fillMaxWidth()){Text(if(proofUri!=null)"Foto dipilih" else if(original?.proofUrl?.isNotBlank()==true)"Ganti bukti foto" else "Ambil bukti foto dari galeri")}
   if(msg.isNotBlank())Text(msg,color=Color.Red,fontSize=11.sp)
  }},confirmButton={TextButton(enabled=!saving,onClick={val a=amount.toLongOrNull();when{member==null->msg="Pilih anggota";a==null||a<=0->msg="Nominal tidak valid";!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))->msg="Tanggal harus YYYY-MM-DD";else->scope.launch{saving=true;try{val photo=proofUri?.let{repo.upload(ctx.contentResolver,it)}?:original?.proofUrl.orEmpty();repo.save(original,cat,type,a,date,note.trim(),member,photo,uid,rows);editor=false;refresh()}catch(e:Exception){msg=e.localizedMessage?:"Gagal menyimpan"}finally{saving=false}}}}){Text(if(saving)"Menyimpan" else "Simpan")}},dismissButton={TextButton(onClick={editor=false}){Text("Batal")}})
 }
 if(removing!=null){val e=removing!!;AlertDialog(onDismissRequest={removing=null},title={Text("Hapus transaksi?")},text={Text("Hapus ${e.type} milik ${e.memberName}?")},confirmButton={TextButton(onClick={scope.launch{try{repo.delete(e,rows);removing=null;refresh()}catch(ex:Exception){error=ex.localizedMessage?:"Gagal menghapus";removing=null}}}){Text("Hapus",color=Color.Red)}},dismissButton={TextButton(onClick={removing=null}){Text("Batal")}})}
}
