package com.oz_coden.mtno.forge;

import java.util.Optional;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;

/** Keep JEI optional. Only the recipe ID crosses the network. */
final class JeiCrafting implements IRecipeTransferHandler<TerminalMenu,CraftingRecipe> {
    private final IRecipeTransferHandlerHelper helper;
    JeiCrafting(IRecipeTransferHandlerHelper helper){this.helper=helper;}
    @Override public Class<TerminalMenu> getContainerClass(){return TerminalMenu.class;}
    @Override public Optional<MenuType<TerminalMenu>> getMenuType(){return Optional.of(MTNO.TERMINAL_MENU.get());}
    @Override public RecipeType<CraftingRecipe> getRecipeType(){return RecipeTypes.CRAFTING;}
    @Override public IRecipeTransferError transferRecipe(TerminalMenu menu,CraftingRecipe recipe,
            IRecipeSlotsView slots,Player player,boolean max,boolean execute){
        if(menu.factoryPage||!Order.supported(recipe)||recipe.getId().toString().length()>256)
            return helper.createInternalError();
        if(!menu.orderPage&&!menu.hasBench())
            return helper.createUserErrorWithTooltip(Component.translatable("gui.mtno.jei.bench"));
        if(menu.orderPage&&!Bank.allowed(recipe.getResultItem(player.level().registryAccess())))
            return helper.createUserErrorWithTooltip(Component.translatable("gui.mtno.jei.manual"));
        if(execute){
            int action=menu.orderPage?TerminalMenu.QUOTE
                    :(max?TerminalMenu.PLACE_MAX:TerminalMenu.PLACE_RECIPE);
            if(!menu.orderPage)menu.showGrid=true;
            TerminalPackets.send(new TerminalPackets.Action(menu.containerId,menu.stockRevision(),action,menu.orderPage?(max?-8:-1):0,recipe.getId().toString()));
        }
        return null;
    }
}
