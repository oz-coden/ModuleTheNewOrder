import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import java.lang.reflect.*;
import mezz.jei.api.recipe.transfer.*;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.helpers.IJeiHelpers;
import net.minecraft.world.inventory.*;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.constants.RecipeTypes;
import com.oz_coden.mtno.forge.TerminalMenu;
import java.util.concurrent.atomic.*;
import com.oz_coden.mtno.forge.MtnoJei;
@SuppressWarnings("removal")
public class GhostProbe {
    public static void main(String[] args) throws Exception {
        AtomicInteger count=new AtomicInteger();
        var handlers=(IGuiHandlerRegistration)Proxy.newProxyInstance(GhostProbe.class.getClassLoader(),
                new Class[]{IGuiHandlerRegistration.class},(obj,method,a)->{
            if(!method.getName().equals("addGhostIngredientHandler")||
                    !((Class<?>)a[0]).getName().endsWith(".MachineScreen")||
                    !(a[1] instanceof IGhostIngredientHandler<?> handler))throw new AssertionError();
            var typed=(ITypedIngredient<?>)Proxy.newProxyInstance(GhostProbe.class.getClassLoader(),new Class[]{ITypedIngredient.class},
                    (p,m,v)->"getIngredient".equals(m.getName())?"not an item":null);
            if(!handler.shouldHighlightTargets()||!handler.getTargetsTyped(null,typed,true).isEmpty())throw new AssertionError();
            handler.onComplete();count.incrementAndGet();return null;
        });
        new MtnoJei().registerGuiHandlers(handlers);
        if(count.get()!=1)throw new AssertionError();
        var transfers=new IRecipeTransferRegistration(){
            public IJeiHelpers getJeiHelpers(){return null;}
            public IRecipeTransferHandlerHelper getTransferHelper(){return null;}
            public <C extends AbstractContainerMenu,R> void addRecipeTransferHandler(
                    IRecipeTransferHandler<C,R> transfer,RecipeType<R> type){
                if(!transfer.getContainerClass().equals(TerminalMenu.class)
                        ||!transfer.getRecipeType().equals(RecipeTypes.CRAFTING)||!type.equals(RecipeTypes.CRAFTING))
                    throw new AssertionError("Unexpected transfer handler");
                count.incrementAndGet();
            }
            public <C extends AbstractContainerMenu,R> void addRecipeTransferHandler(
                    Class<? extends C> c, MenuType<C> type,RecipeType<R> r,int a,int b,int d,int e){throw new AssertionError();}
            public <C extends AbstractContainerMenu,R> void addRecipeTransferHandler(IRecipeTransferInfo<C,R> info){throw new AssertionError();}
            public <C extends AbstractContainerMenu> void addUniversalRecipeTransferHandler(IUniversalRecipeTransferHandler<C> handler){throw new AssertionError();}
            public <C extends AbstractContainerMenu,R> void addUniversalRecipeTransferHandler(IRecipeTransferHandler<C,R> handler){throw new AssertionError();}
        };
        new MtnoJei().registerRecipeTransferHandlers(transfers);
        if(count.get()!=2)throw new AssertionError("No terminal recipe transfer");
        System.out.println("Crafting transfer registration for TerminalMenu passed");
        System.out.println("JEI registration, target highlighting and non-item rejection passed");
    }
}
