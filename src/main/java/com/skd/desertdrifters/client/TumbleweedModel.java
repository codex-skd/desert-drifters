// Derived from Tumbleweed by konwboj (LGPL v3), modified for NeoForge 1.21.1 by Stalking Dragons, 2026-12-23.
package com.skd.desertdrifters.client;

import com.skd.desertdrifters.entity.TumbleweedEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public class TumbleweedModel extends HierarchicalModel<TumbleweedEntity> {

    private final ModelPart root;

    public TumbleweedModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();

        var expand = new CubeDeformation(0.1f); // Prevents z-fighting
        float pi = (float) Math.PI;

        parts.addOrReplaceChild("planes1",
                CubeListBuilder.create()
                        .addBox(0, -8, -8, 0, 16, 16, expand)
                        .addBox(-8, 0, -8, 16, 0, 16, expand)
                        .addBox(-8, -8, 0, 16, 16, 0, expand),
                PartPose.ZERO
        );

        parts.addOrReplaceChild("planes2",
                CubeListBuilder.create()
                        .addBox(0, -8, -8, 0, 16, 16, expand)
                        .addBox(-8, -8, 0, 16, 16, 0, expand),
                PartPose.rotation(0, pi / 4f, 0)
        );

        parts.addOrReplaceChild("planes3",
                CubeListBuilder.create()
                        .addBox(0, -8, -8, 0, 16, 16, expand)
                        .addBox(-8, 0, -8, 16, 0, 16, expand),
                PartPose.rotation(0, 0, pi / 4f)
        );

        parts.addOrReplaceChild("planes4",
                CubeListBuilder.create()
                        .addBox(-8, 0, -8, 16, 0, 16, expand)
                        .addBox(-8, -8, 0, 16, 16, 0, expand),
                PartPose.rotation(pi / 4f, 0, 0)
        );

        return LayerDefinition.create(mesh, 16, 16);
    }

    @Override
    public void setupAnim(TumbleweedEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }

    @Override
    public ModelPart root() {
        return root;
    }
}
