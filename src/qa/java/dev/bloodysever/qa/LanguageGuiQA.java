package dev.bloodysever.qa;

import java.util.concurrent.CompletableFuture;
import dev.bloodysever.*;
import dev.bloodysever.client.SeverConfigScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Walk every real settings page using both language resource sets. No world is opened. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class LanguageGuiQA {
    private static int stage,age,page,language;
    private static CompletableFuture<Void> reload;
    private static final String[] LANGUAGES={"zh_cn","en_us"};
    private static void require(String key){if(!I18n.exists(key) || I18n.get(key).equals(key))throw new AssertionError("Missing "+LANGUAGES[language]+" translation: "+key);}
    private static void load(Minecraft mc){mc.options.languageCode=LANGUAGES[language];mc.getLanguageManager().setSelected(LANGUAGES[language]);reload=mc.reloadResourcePacks();stage=1;age=0;}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.langQA"))return;
        var mc=Minecraft.getInstance();mc.options.pauseOnLostFocus=false;age++;
        if(stage==0 && mc.screen!=null && mc.getOverlay()==null){mc.setScreen(new TitleScreen());load(mc);}
        else if(stage==1 && reload.isDone() && mc.screen instanceof TitleScreen){
            reload.join();for(var option:ConfigValues.Option.values()){require(option.label());require(option.hint());}
            for(var suffix:new String[]{"title","scope.defaults","on","off","previous","next","cancel","reset","save","saving","status.defaults"})require("config.bloodysever."+suffix);
            require("entity.bloodysever.blood_drop");require("entity.bloodysever.blood_decal");
            var info=net.minecraftforge.fml.ModList.get().getModContainerById(BloodySever.ID).orElseThrow().getModInfo();
            mc.setScreen(net.minecraftforge.client.ConfigScreenHandler.getScreenFactoryFor(info).orElseThrow().apply(mc,new TitleScreen()));
            stage=2;page=0;age=0;
        }else if(stage==2 && age>=10){
            int total=(ConfigValues.Option.values().length+3)/4;String key="config.bloodysever.page."+page;require(key);
            if(I18n.get(key,page+1,total).contains("%s"))throw new AssertionError("Unformatted page title");
            System.out.println("LANGUAGE_GUI_PAGE_PASS language="+LANGUAGES[language]+" page="+(page+1)+" title="+I18n.get(key,page+1,total));
            if(page>=5)net.minecraft.client.Screenshot.grab(mc.gameDirectory,"settings-"+LANGUAGES[language]+"-page-"+(page+1)+".png",mc.getMainRenderTarget(),m->{});
            if(++page<total){mc.screen.children().stream().filter(c->c instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("config.bloodysever.next")).map(c->(Button)c).findFirst().orElseThrow().onPress();age=0;}
            else{mc.setScreen(new TitleScreen());if(++language<LANGUAGES.length)load(mc);else{System.out.println("LANGUAGE_GUI_ALL_PASS languages=2 pages="+total+" options="+ConfigValues.Option.values().length);stage=3;age=0;}}
        }else if(stage==3 && age>10)mc.stop();
    }
}
