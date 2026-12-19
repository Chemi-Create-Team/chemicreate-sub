package net.createkombinat.mixin;

import java.util.*;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.fluids.*;
import net.createkombinat.thermal.*;
import net.createkombinat.block.entity.*;
import net.createmod.catnip.data.Pair;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native pumping with flow controls and shared-inventory reservations. */
@Mixin(value=FluidNetwork.class,remap=false)
public class NativeFluidNetworkMixin {
    @Shadow Level world;
    @Shadow BlockFace start;
    @Shadow FluidStack fluid;
    @Shadow com.simibubi.create.foundation.ICapabilityProvider<IFluidHandler> source;
    @Shadow List<Pair<BlockFace,FlowSource>> targets;
    @Shadow private PipeConnection get(BlockFace location){throw new AssertionError();}
    @Unique private final Map<BlockPos,Integer> createKombinat$reserved=new HashMap<>();
    @Unique private final Map<Object,Integer> createKombinat$promised=new IdentityHashMap<>();
    @Unique private final FluidRoutes createKombinat$routes=new FluidRoutes();
    /** 配管は気体を実体積で運ぶ: tick ごとに今運んでいる気体の圧力・温度で標準 mB に換算する(液体は 1)。 */
    @WrapOperation(method="tick",at=@At(value="FIELD",target="Lcom/simibubi/create/content/fluids/FluidNetwork;transferSpeed:I",opcode=org.objectweb.asm.Opcodes.GETFIELD))
    private int createKombinat$gasVolume(FluidNetwork network,Operation<Integer> original){
        return net.createkombinat.transport.GasTransport.scale(original.call(network),fluid);
    }
    @Inject(method="reset",at=@At("HEAD"))
    private void createKombinat$reset(CallbackInfo ci){createKombinat$routes.clear();}
    @Inject(method="tick",at=@At("HEAD"))
    private void createKombinat$begin(CallbackInfo ci){createKombinat$reserved.clear();createKombinat$promised.clear();if(source instanceof com.simibubi.create.foundation.ICapabilityProvider.BlockCapabilityCacheProvider<?,?> provider && ((CapabilityProviderAccess)provider).createKombinat$invalid())source=null;}
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/neoforged/neoforge/fluids/FluidStack;setAmount(I)V",ordinal=1))
    private void createKombinat$removeMixtureRemainder(FluidStack stack,int remaining,Operation<Void> original){
        if(net.createkombinat.mixture.MixtureHelper.isMixture(stack) && remaining<=stack.getAmount())stack.shrink(stack.getAmount()-remaining);
        else original.call(stack,remaining);
    }
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/neoforged/neoforge/fluids/FluidStack;isSameFluidSameComponents(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/FluidStack;)Z"))
    private boolean createKombinat$mixtureFlow(FluidStack a,FluidStack b,Operation<Boolean> original){
        if(net.createkombinat.mixture.MixtureHelper.isMixture(a) && net.createkombinat.mixture.MixtureHelper.isMixture(b) || original.call(a,b))return true;
        // A tank's gas leaves at its own pressure, which falls as it is drawn, and a boiling stream's vapour share changes as it is drawn: parcels that differ only in kelvin, pascal or vapour share are one stream, as in the pipes.
        // next to a smart pipe with a fluid filter, pure liquid and pure gas stay two streams: the pump takes what the filter lets through, never the other phase
        return net.createkombinat.thermal.FluidThermal.sameStream(a,b) && (net.createkombinat.thermal.FluidState.gas(a)==net.createkombinat.thermal.FluidState.gas(b) || !createKombinat$filtered());
    }
    /** A pump's gas follows the pipes that other gases have joined: their flow carries its fluid among others. */
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/neoforged/neoforge/fluids/FluidStack;isSameFluidSameComponents(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/FluidStack;)Z",ordinal=0))
    private boolean createKombinat$joinedFlow(FluidStack flow,FluidStack pumped,Operation<Boolean> original){
        return original.call(flow,pumped) || net.createkombinat.transport.GasJunction.joins(pumped,flow);
    }
    @Unique private boolean createKombinat$filtered(){
        for(var at:List.of(start.getPos(),start.getConnectedPos()))for(var side:net.minecraft.core.Direction.values())
            if(world.getBlockEntity(at.relative(side)) instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity smart
                && smart.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour.TYPE) instanceof com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour filter && !filter.getFilter().isEmpty())return true;
        return false;
    }
    @Unique private int createKombinat$budget(int requested){
        int total=0;var reserved=new HashMap<BlockPos,Integer>();
        for(var target:targets){var path=createKombinat$routes.path(world,start,target.getFirst());if(path.isEmpty())continue;var controls=createKombinat$routes.controls(path);
            int n=FlowQuota.remaining(world,controls,reserved,requested-total);
            FlowQuota.accept(world,controls,reserved,n,false);total+=n;if(total>=requested)return requested;
        }
        return total;
    }
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/neoforged/neoforge/fluids/capability/IFluidHandler;drain(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/neoforged/neoforge/fluids/FluidStack;"))
    private FluidStack createKombinat$limitSource(IFluidHandler source,FluidStack request,IFluidHandler.FluidAction action,Operation<FluidStack> original){int n=createKombinat$budget(request.getAmount());return n==0 ? FluidStack.EMPTY : original.call(source,request.copyWithAmount(n),action);}
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/neoforged/neoforge/fluids/capability/IFluidHandler;drain(ILnet/neoforged/neoforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/neoforged/neoforge/fluids/FluidStack;"))
    private FluidStack createKombinat$limitGeneric(IFluidHandler source,int request,IFluidHandler.FluidAction action,Operation<FluidStack> original){int n=createKombinat$budget(request);return n==0 ? FluidStack.EMPTY : original.call(source,n,action);}
    @Unique private Object createKombinat$inventory(BlockFace face,IFluidHandler handler){
        var be=world.getBlockEntity(face.getConnectedPos());
        if(be instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity tank)return tank.getControllerBE();
        if(be instanceof StirredTankBlockEntity tank)return tank.getControllerBE();
        var owner=net.createkombinat.thermal.FluidOwners.at(world,face.getConnectedPos());if(owner!=null)return owner;
        return handler;
    }
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/neoforged/neoforge/fluids/capability/IFluidHandler;fill(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/neoforged/neoforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int createKombinat$exchange(IFluidHandler target,FluidStack stack,IFluidHandler.FluidAction action,Operation<Integer> original,@Local Pair<BlockFace,FlowSource> pair,@Local(name="toTransfer") int portion){
        if(world.isClientSide || stack.isEmpty())return original.call(target,stack,action);
        if(!net.createkombinat.mixture.MixtureHelper.isMixture(stack)){var last=get(pair.getFirst());if(last!=null)stack=net.createkombinat.transport.GasJunction.component(stack,last.provideOutboundFlow());}
        int prior=action.simulate() ? Math.max(0,stack.getAmount()-portion) : 0;
        var path=createKombinat$routes.path(world,start,pair.getFirst());var controls=createKombinat$routes.controls(path);
        int allowed=FlowQuota.remaining(world,controls,action.simulate() ? createKombinat$reserved : Map.of(),stack.getAmount()-prior);
        Object owner=createKombinat$inventory(pair.getFirst(),target);
        int promised=action.simulate() ? createKombinat$promised.getOrDefault(owner,0) : 0;
        if(promised>prior)allowed=Math.min(allowed,Math.max(0,original.call(target,stack.copyWithAmount(promised+allowed),action)-promised));
        if(allowed<=0)return prior;
        int filled=original.call(target,stack.copyWithAmount(prior+allowed),action),net=Math.max(0,filled-prior);
        FlowQuota.accept(world,controls,createKombinat$reserved,net,action.execute());
        if(action.simulate()){createKombinat$promised.merge(owner,net,Integer::sum);}
        else if(filled>0){
            createKombinat$routes.observe(world,path,stack.copyWithAmount(filled));
        }
        return filled;
    }
}
