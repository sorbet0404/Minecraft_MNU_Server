/*     */ package org.mnu.style_mnu.commands;
/*     */ 
/*     */ import java.util.Map;
/*     */ import net.md_5.bungee.api.ChatColor;
/*     */ import org.bukkit.Bukkit;
/*     */ import org.bukkit.World;
/*     */ import org.bukkit.command.Command;
/*     */ import org.bukkit.command.CommandExecutor;
/*     */ import org.bukkit.command.CommandSender;
/*     */ import org.bukkit.entity.ArmorStand;
/*     */ import org.bukkit.entity.Player;
/*     */ import org.mnu.style_mnu.Style_mnu;
/*     */ import org.mnu.style_mnu.manager.TitleManager;
/*     */ 
/*     */ public class TitleCommand implements CommandExecutor {
/*     */   private final Style_mnu plugin;
/*     */   private final TitleManager titleManager;
/*     */   
/*     */   public TitleCommand(Style_mnu plugin, TitleManager titleManager) {
/*  20 */     this.plugin = plugin;
/*  21 */     this.titleManager = titleManager; } public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
/*     */     Player targetGive;
/*     */     String titleToGive;
/*     */     Player targetDelete;
/*     */     int worldRemovedCount;
/*  26 */     if (args.length == 0) {
/*  27 */       sender.sendMessage(String.valueOf(ChatColor.GOLD) + "--- 칭호 명령어 사용법 ---");
/*  28 */       sender.sendMessage(String.valueOf(ChatColor.AQUA) + "/title set - 칭호 선택 GUI를 엽니다.");
/*  29 */       sender.sendMessage(String.valueOf(ChatColor.AQUA) + "/title list - 모든 칭호 목록을 봅니다.");
/*  30 */       sender.sendMessage(String.valueOf(ChatColor.AQUA) + "/title give <플레이어> <칭호> - 칭호를 부여합니다. (OP)");
/*  31 */       sender.sendMessage(String.valueOf(ChatColor.AQUA) + "/title delete <플레이어> - 칭호를 회수합니다. (OP)");
/*  32 */       sender.sendMessage(String.valueOf(ChatColor.AQUA) + "/title cleanup - 유령 칭호를 제거합니다. (OP)");
/*  33 */       return true;
/*     */     } 
/*     */     
/*  36 */     switch (args[0].toLowerCase())
/*     */     { case "set":
/*  38 */         if (!(sender instanceof Player)) {
/*  39 */           sender.sendMessage("이 명령어는 플레이어만 사용할 수 있습니다.");
/*  40 */           return true;
/*     */         } 
/*  42 */         this.titleManager.openTitleGui((Player)sender, 1);
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */ 
/*     */         
/* 132 */         return true;case "give": this.plugin.getLogger().info("[플러그인] /title give 명령어 수신. 실행자: " + sender.getName() + ", 대상: " + args[1] + ", 칭호: " + args[2]); if (sender instanceof Player && !sender.isOp()) { sender.sendMessage(String.valueOf(ChatColor.RED) + "이 명령어를 사용할 권한이 없습니다."); return true; }  if (args.length < 3) { sender.sendMessage(String.valueOf(ChatColor.RED) + "사용법: /title give <플레이어> <칭호이름>"); return true; }  targetGive = Bukkit.getPlayer(args[1]); titleToGive = args[2]; if (targetGive == null) { sender.sendMessage(String.valueOf(ChatColor.RED) + "플레이어 '" + String.valueOf(ChatColor.RED) + "'를 찾을 수 없습니다."); return true; }  if (!this.titleManager.getAvailableTitles().containsKey(titleToGive)) { sender.sendMessage(String.valueOf(ChatColor.RED) + "칭호 '" + String.valueOf(ChatColor.RED) + "'를 찾을 수 없습니다."); return true; }  this.titleManager.awardTitle(targetGive, titleToGive); if (sender instanceof Player) { String givenTitleDisplay = "§l" + TitleManager.translateColorCodes(((Map)this.titleManager.getAvailableTitles().get(titleToGive)).get("title").toString()); sender.sendMessage(String.valueOf(ChatColor.GREEN) + String.valueOf(ChatColor.GREEN) + "님에게 " + targetGive.getName() + "§a 칭호를 성공적으로 부여했습니다."); }  return true;case "delete": if (!sender.isOp()) { sender.sendMessage(String.valueOf(ChatColor.RED) + "이 명령어를 사용할 권한이 없습니다."); return true; }  if (args.length < 2) { sender.sendMessage(String.valueOf(ChatColor.RED) + "사용법: /title delete <플레이어>"); return true; }  targetDelete = Bukkit.getPlayer(args[1]); if (targetDelete == null) { sender.sendMessage(String.valueOf(ChatColor.RED) + "플레이어 '" + String.valueOf(ChatColor.RED) + "'를 찾을 수 없습니다."); return true; }  this.titleManager.setPlayerTitle(targetDelete, null); sender.sendMessage(String.valueOf(ChatColor.GREEN) + String.valueOf(ChatColor.GREEN) + "님의 칭호를 성공적으로 제거했습니다."); targetDelete.sendMessage(String.valueOf(ChatColor.YELLOW) + "관리자에 의해 칭호가 제거되었습니다."); return true;case "list": sender.sendMessage(String.valueOf(ChatColor.GOLD) + "--- 전체 칭호 목록 ---"); for (String titleKey : this.titleManager.getAvailableTitles().keySet()) { String titleDisplay = "§l" + TitleManager.translateColorCodes(((Map)this.titleManager.getAvailableTitles().get(titleKey)).get("title").toString()); sender.sendMessage("- " + titleKey + " (" + titleDisplay + "§r)"); }  return true;case "cleanup": if (!(sender instanceof Player)) { sender.sendMessage("이 명령어는 콘솔에서 사용할 수 없습니다."); return true; }  if (!sender.isOp()) { sender.sendMessage(String.valueOf(ChatColor.RED) + "이 명령어를 사용할 권한이 없습니다."); return true; }  sender.sendMessage(String.valueOf(ChatColor.YELLOW) + "서버 전체 월드에서 모든 유령 칭호 아머스탠드를 강제 제거합니다..."); worldRemovedCount = 0; for (World world : Bukkit.getWorlds()) { for (ArmorStand stand : world.getEntitiesByClass(ArmorStand.class)) { if (stand.isInvisible() && stand.getCustomName() != null) { stand.remove(); worldRemovedCount++; }  }  }  sender.sendMessage(String.valueOf(ChatColor.GREEN) + "총 " + String.valueOf(ChatColor.GREEN) + "개의 칭호 아머스탠드를 제거했습니다."); return true; }  sender.sendMessage(String.valueOf(ChatColor.RED) + "알 수 없는 명령어입니다. /title 을 입력하여 사용법을 확인하세요."); return true;
/*     */   }
/*     */ }


/* Location:              C:\minecraft_server\plugins\style_mnu-1.0-SNAPSHOT.jar!\org\mnu\style_mnu\commands\TitleCommand.class
 * Java compiler version: 21 (65.0)
 * JD-Core Version:       1.1.3
 */