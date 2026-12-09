package dev.bloodysever.client;

import java.util.*;
import dev.bloodysever.*;
import dev.bloodysever.ConfigValues.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** No extra configuration mod is required. World changes are validated by the server. */
public final class SeverConfigScreen extends Screen {
    private final Screen parent;
    private final Map<Option,String> texts=new EnumMap<>(Option.class);
    private CompoundTag draft=ConfigValues.defaults().tag();
    private boolean opened,loaded,editable,saving,defaults,error;
    private boolean previewEnabled;
    private boolean localSaved;
    private static int localPage(){return (Option.values().length+3)/4;}
    private int page,left,panelWidth,rowStep;
    private Component status=Component.empty();
    private Button save;
    private final List<EditBox> fields=new ArrayList<>();
    private static Component tr(String key,Object... args){return Component.translatable("config.bloodysever."+key,args);}
    public SeverConfigScreen(Screen parent){super(tr("title"));this.parent=parent;}
    public static void receive(ConfigPackets.Snapshot message){var mc=Minecraft.getInstance();if(mc.screen instanceof SeverConfigScreen screen)screen.accept(message);}
    private void accept(ConfigPackets.Snapshot message){
        var values=ConfigValues.parse(message.values());
        if(values==null){status=tr("status.invalid");error=true;return;}
        draft=values.tag();fillTexts();loaded=true;editable=message.editable();saving=false;
        status=tr("status."+message.message());error=message.message().equals("failed") || message.message().equals("invalid");rebuild();
    }
    private void fillTexts(){
        texts.clear();for(var option:Option.values())if(!option.bool){double value=draft.getDouble(option.key)*option.displayScale;texts.put(option,java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString());}
    }
    @Override protected void init(){
        if(!opened){
            opened=true;defaults=minecraft.level==null;
            previewEnabled=PreviewConfig.CUT_TRAJECTORY.get();
            if(defaults){try{draft=ConfigValues.readDefaults().tag();status=tr("status.defaults");editable=true;}catch(RuntimeException ex){status=tr("status.failed");error=true;}loaded=true;fillTexts();}
            else{status=tr("status.loading");fillTexts();ConfigPackets.request();}
        }
        rebuild();
    }
    private void rebuild(){
        if(minecraft==null)return;
        clearWidgets();fields.clear();panelWidth=Math.min(440,width-24);left=(width-panelWidth)/2;rowStep=Math.min(38,Math.max(26,(height-116)/4));
        int valueX=left+panelWidth-110;
        for(int index=0;index<4;index++){
            if(page*4+index>=Option.values().length)break;
            Option option=Option.values()[page*4+index];int y=52+index*rowStep;
            if(option.bool){
                var toggle=Button.builder(tr(draft.getBoolean(option.key)?"on":"off"),button->{draft.putBoolean(option.key,!draft.getBoolean(option.key));button.setMessage(tr(draft.getBoolean(option.key)?"on":"off"));}).bounds(valueX,y,100,20).build();
                toggle.active=loaded && editable && !saving;addRenderableWidget(toggle);
            }else if(option==Option.BLOOD_VOLUME){
                var slider=new AbstractSliderButton(valueX,y,100,20,Component.empty(),draft.getDouble(option.key)){
                    {updateMessage();}
                    @Override protected void updateMessage(){setMessage(Component.literal(Math.round(value*100)+"%"));}
                    @Override protected void applyValue(){draft.putDouble(option.key,value);texts.put(option,Double.toString(value*100));}
                };
                slider.active=loaded && editable && !saving;addRenderableWidget(slider);
            }else{
                var field=new EditBox(font,valueX,y,100,20,Component.translatable(option.label()));field.setMaxLength(16);field.setValue(texts.getOrDefault(option,""));field.setResponder(value->texts.put(option,value));field.setEditable(loaded && editable && !saving);addRenderableWidget(field);fields.add(field);
            }
        }
        if(page==localPage())addRenderableWidget(Button.builder(tr(previewEnabled?"on":"off"),button->{previewEnabled=!previewEnabled;localSaved=false;button.setMessage(tr(previewEnabled?"on":"off"));}).bounds(valueX,52,100,20).build());
        addRenderableWidget(Button.builder(tr("previous"),button->{page--;rebuild();}).bounds(left,height-56,84,20).build()).active=page>0;
        addRenderableWidget(Button.builder(tr("next"),button->{page++;rebuild();}).bounds(left+panelWidth-84,height-56,84,20).build()).active=page<localPage();
        int buttonWidth=(panelWidth-12)/3;
        addRenderableWidget(Button.builder(tr("cancel"),button->onClose()).bounds(left,height-28,buttonWidth,20).build());
        var reset=addRenderableWidget(Button.builder(tr("reset"),button->{if(page==localPage()){previewEnabled=false;localSaved=false;}else{draft=ConfigValues.defaults().tag();fillTexts();}status=tr("status.reset");error=false;rebuild();}).bounds(left+buttonWidth+6,height-28,buttonWidth,20).build());reset.active=page==localPage() || loaded && editable && !saving;
        save=addRenderableWidget(Button.builder(tr(saving?"saving":"save"),button->save()).bounds(left+2*(buttonWidth+6),height-28,buttonWidth,20).build());save.active=page==localPage() || loaded && editable && !saving;
    }
    private void save(){
        if(page==localPage()){
            try{PreviewConfig.CUT_TRAJECTORY.set(previewEnabled);PreviewConfig.SPEC.save();localSaved=true;status=tr("status.savedLocal");error=false;}
            catch(RuntimeException failure){status=tr("status.failed");error=true;}
            return;
        }
        if(!loaded || !editable || saving)return;
        var values=draft.copy();
        for(var option:Option.values())if(!option.bool){
            try{
                double number=Double.parseDouble(texts.getOrDefault(option,""))/option.displayScale;
                if(!option.valid(number))throw new NumberFormatException();
                option.put(values,option.integer?(Object)(int)Math.round(number):number);
            }catch(NumberFormatException ex){page=option.ordinal()/4;status=tr("status.range",Component.translatable(option.label()),format(option.min*option.displayScale),format(option.max*option.displayScale));error=true;rebuild();return;}
        }
        var parsed=ConfigValues.parse(values);if(parsed==null){status=tr("status.invalid");error=true;return;}
        if(defaults){try{parsed.writeDefaults();draft=parsed.tag();status=tr("status.savedDefaults");error=false;}catch(Exception ex){status=tr("status.failed");error=true;}}
        else{saving=true;status=tr("status.saving");error=false;rebuild();ConfigPackets.update(parsed);}
    }
    private static String format(double value){return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();}
    @Override public void tick(){for(var field:fields)field.tick();}
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partial){
        renderBackground(graphics);
        graphics.fill(left-6,43,left+panelWidth+6,height-64,0xCE111820);
        graphics.drawCenteredString(font,title,width/2,12,0xF2F5F8);
        graphics.drawCenteredString(font,tr(page==localPage()?"scope.local":defaults?"scope.defaults":minecraft.getSingleplayerServer()!=null?"scope.world":"scope.server"),width/2,28,0x9DACBA);
        for(int index=0;index<4;index++){
            if(page*4+index>=Option.values().length)break;
            Option option=Option.values()[page*4+index];int y=52+index*rowStep;
            graphics.drawString(font,Component.translatable(option.label()),left+8,y+5,0xE6EDF3);
            String hint=font.plainSubstrByWidth(Component.translatable(option.hint()).getString(),panelWidth-18);
            graphics.drawString(font,hint,left+8,y+23,0x91A3B3);
        }
        if(page==localPage()){
            graphics.drawString(font,tr("cutTrajectoryPreview"),left+8,57,0xE6EDF3);
            graphics.drawWordWrap(font,tr("cutTrajectoryPreview.hint"),left+8,80,panelWidth-18,0x91A3B3);
            graphics.drawString(font,"config/bloodysever-client.toml",left+8,132,0x91A3B3);
        }
        graphics.drawCenteredString(font,page==localPage() && !error?tr(localSaved?"status.savedLocal":"status.local"):status,width/2,height-73,error?0xFF9990:0x7FD8B4);
        graphics.drawCenteredString(font,tr("page."+page,page+1,localPage()+1),width/2,height-50,0xC6D3DF);
        super.render(graphics,mouseX,mouseY,partial);
    }
}
