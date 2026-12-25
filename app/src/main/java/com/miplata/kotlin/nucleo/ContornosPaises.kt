package com.miplata.kotlin.nucleo

/* 🌎 El contorno de los países de la zona, para saber sin internet por cuáles pasa una ruta.
   Natural Earth 1:10m (dominio público, por el paquete world-atlas 2), simplificado a unos 600 m en las fronteras.
   Cada contorno va codificado como "polyline" con 3 decimales (lat, lon). Lo lee PaisesRuta. */
internal object ContornosPaises {
    val DATOS: Map<String, List<String>> by lazy { mapOf(
        "AR" to listOf(
            "jqk@pfbC}E}CmCmDeFLEqBkBiCqAsF}AFiAk@cEc@mAgAIq@RkBe@MaCqNa@q@u@c@Iy@u@UyDMkIcBIc@zA{F~@aAfB[\\{DVi@zGcGx@qB]yG[q@\\sFIgZpA}JhAgCRoAWgALy@t@yB`B}Af@M`@?" +
                "dBx@rA}AnALd@q@|Aq@dBkBrCx@t@G\\q@jBq@`@aAj@[hBFXU|AGLi@WD_E_AoC?mHuAiEsDiJwCw@gAeHkBa@y@sBc@K[@uF~AoC_ByBImAFkf@QgHRsB`Gi@zBqEhAc@FSf@y@?LXMd@Td@O^yBt" +
                "AmA`@kBjAaAvAgCh@eDt@GDc@nA_A`Bj@n@{BzAFTk@n@\\Pc@bDkBh@aAtA_ApC}ArA?nBcBzB_F~AmAf@gAj@]|AMzAaCDyBnBaCLmAv@RbAq@PcB`AeBHmAr@aCrAq@bAsB?_AdAoA\\_AtA?`@Td" +
                "Ay@Zq@pDsBd@_AUoAvBaE?wEf@oADgCRy@pAk@?gAz@cBVwEt@oAVkFEwCi@oCFoApLoU`CyBb@oCzAoCv@c@dBoCjBgA~E}LN}Az@mALaAfG}JLoCVw@^]pAuLf@gAnFiEBq@iBiC?c@nBsD\\U~@c" +
                "D?oA|@c@R_FtByBhAqBrDeBb@_AdDy@vAaCt@c@rF\\h@lAx@TEtAdAT\\`ClA~@\\[Jk@rA|A\\fAfBk@d@b@t@rBX?Lq@V?tBjBZ}AX?xDbGlA`ErClAg@r@b@?t@wAZ?z@`C`BM|@LhCtA~@w@f@b@n" +
                "BZ`@G`BcBf@x@hA]LNMbB|@TxC?RlA|@SVZCbBj@Tp@y@d@MR\\DzAj@b@t@dDt@FV]|AfA`AFDZk@\\DT~@b@bAGRLLdBbAfAnA?x@oAf@UjC?kAyDk@{OZ_FSoEhCsRfDkKS{FLcBp@_Ad@aCbAsBG" +
                "oEaBiE_@oCXgArCaEKgAgAeBc@oCR_CbEmD`AyBK_AaDeBe@i@sA]aB?u@uCmAgAq@}A`AqGIoCLk@fCmArAaEiDiEEq@u@oAgBM}@]_C`A]G[uAkAM_@]AoC]SgCOeAw@_@gAI}Aq@eB?q@j@kBCy" +
                "BWc@k@GoA\\a@MqBaCe@mDy@i@gDaAg@mA?}ATc@g@k@}A[iCTkE{DwC[sAc@oC?mAq@aBp@_Ck@qEb@SEQwA]M{BLeBq@k@?iAx@aFp@]yBiBj@c@G?kBdA[Ek@b@gA`@[|AUY]{@Fs@_A{@G[[LoA" +
                "y@q@Aq@D]rAy@g@SDkBcBp@DeBcAgAIc@rB\\b@?d@]Li@_BMj@s@KmAp@aA~Bc@q@qB~@k@hAUhANhAaAhA[rHGbCgCbEaAxD_CnAOhF`CtFUd@j@z@UfBb@tCEb@LRp@RFr@y@bALDk@~Fi@xFxBP" +
                "x@lBDh@r@`@Up@TLRwAvA`Bp@i@tAHTjA?CtAn@TnCtCFfAQx@k@?]j@vEjBx@?Nx@pAp@?h@cAnA~@Gt@b@?TsA\\GpBF\\VDdA[x@xD_Ax@Gb@|BfAVp@k@\\\\Tj@?RZC~@ZdB]h@s@EFZb@j@bCb@V" +
                "jBlAGvCb@Jj@pAbBDp@a@jBLb@pAuAj@[RDWnAH~@PTv@Lu@rBLj@tBxBIjBZb@dALNnAhBRjBjBLj@Wx@HZdC|AAj@o@LEh@v@b@dBzBd@~B^r@r@O~@}ChAq@|AZr@b@Hj@mAb@g@vE~@`Cv@UtB" +
                "L|@vE\\TrC?n@b@lA`C~D|Cf@fA^`C^ThDLdAh@fAhClAb@vBDd@\\pAlFbBfC|AfAtA?|CfA`BdD|AZd@j@z@TxFdHfA\\|AlAdDzDVvE\\tAj@x@`AZjGb@pBlDpExDp@tAZ`C?j@RLbCc@lAL~@j@tH" +
                "jKbClAlAEdEyBhDs@jF?f@b@Er@f@xBd@L~BcB|AOfCvAvAZjCM`B~@n@x@hDp@xAnC|@T|CkDxAOvANrHxB\\Tn@xDhAtAf@NdBwArC[dDZfBr@bE_D|@Sz@LlG`Etd@kBfBvPfKc@jHvE`Ox@bRiE" +
                "dAyBzGMfE|JxCeFlCpBjDmAlG}HhUop@pQ_SbGwC|PdMnNb@bKsFlLkRgCkKbc@oCj_@`WdY~Y`QnCzU`n@|Tz{AdIdsAi@lj@qB|LaFxDW~LhEOnBaEdHdDpHiE?hCzE}QvAtAcEnLjHkMnUxBS|J" +
                "zVjBbFhGvHuCpDoH`DFaA|ChCc@sAeHjNrHbPxk@Vll@}HpP_J`t@u@iIsCbB?tJ|AoCpCvL`Tb@pT{HvGzA~FgAxHvC~GoCfEgHlB}UxI~Ep@}Je@cRmBkBmEb@_AzOaIqb@|LyId[r@rCdFtBdV{" +
                "E~GsGeB_GzMXpKjGbRbGdBdKmj@dO`g@nYhWvQ{BpCcDfIrFlI{DzDfFnBkBjH|UzGdDxBUzBeKdGrIkCt^|DtQvAx@hAkBy@dFvCaCpAlXfUdXzI`AdHlJhMnCfXkKvGeQtQsTxBkq@pGsM`RUpM|" +
                "EEvJxFfU}Ds]dJoGKbIrEtAbCeBR|JvG`LrDj@xChR|HnLfDpN~GjDhKfUxQtHhCtFYqGyFyBvCs@t[tFlLbIjF`PDxIkW~WlKcI`DdZkA_ZbJsMlJb`@jMjKjJtC~H[hJ`PsEaNjc@yKvAnJ}AjMh" +
                "CzM_AkRnAgHhBnAgC}L~i@ae@|CdBmA~@}AFgApI{@zMkBdHsAxKIbPyFf\\a@ryBi@dBsCc@y@Ri@j@gCrDmAnC}AzHg@\\qCZ]j@Q|Ck@b@{@q@}AoCgA?aBy@}CGgCyBY?[\\qBvEkBp@iCiCMuAk@" +
                "c@}AUyFEyDjD}D}Aw@dDe@tFZtAfBfCBtAiBzDdBfHtDdHVrDg@fAcATsCFkCfCeHb@wBGcCx@oBtAq@zB{CrFu@T{@MqCkB_Ah@{AnCiAy@}AMiAkBo@c@u@?eCvC_@LaBy@g@FaBjBy@TkAwA_BN" +
                "a@Uu@sBq@i@qBRS[GqRc@Ge@uAO`Ci@h@m@?s@SeCwCqAGk@[iCgCq@oA}@}JmCwEoC}CiC[uELkBh@cBNwBgAiAeDYyBkBaCDkBE][M}A`AsCc@{GfAWtAcAZ]b@]rBg@~@u@p@_ANyBwAqEuAeH}" +
                "EmEs@q@dBo@Mm@aAWuAH}CWgA_EeFs@c@a@UkBb@c@]hAkFWaAq@c@kBTk@j@qArDc@h@g@MuAeDcBjBuCc@w@c@k@b@SE[]WiEcBqB_BsD{@MqCb@aB]gJ|CiDEw@Li@b@oChG_@Um@oGoB}AkDwE" +
                "iATaBlAu@|Cu@j@wA[e@Ra@x@aATy@k@WNeAG_BoAk@j@m@[]gA[wCC_Fg@mA]U]Fy@h@{@LiAkFqC_D_ANsBtAcBjDgAnAkFfCu@`AIdF_AlA[nAh@vEwAlFC`C]LeBMkBZk@[Is@fAcKCq@_AuAC" +
                "s@r@aGkAiGPwAnAuCPuAIoAe@_Ay@s@kAMeBLgBq@k@q@GuAS]k@Mc@?_A`A{AZq@nAs@bMOtQRlDu@lAe@Fq@kBe@MuAv@e@Ey@q@c@?aEjBuAcEqEsDcASeCjB}@zAqBMRtAMb@a@F{@[y@_DY[[" +
                "MiCTsBjDInC]Lq@i@k@?]RWfAL`A[b@O]sA?s@w@yAUk@aEJwAUSkCLeA]y@r@y@xDUfH_@tAu@tAeA`AwAh@mGgA_HL_Cj@_AU_Ab@eAMu@k@mA}CSEsBlAkBc@c@TiAbBs@Tq@McCaCgBi@i@y@B" +
                "aApAw@Rs@iAcBi@iEeAgAgBF{AlA}AEmCb@aD`CmCR}BrB{@?mAaCa@MkB~@wCMiCp@kF_AkCb@{@q@yD]qBb@yBc@wAb@eCdBuEfAsCeD}@k@iAE{@ZmGaCLgCaEkBeATMb@`@p@CZmD~CiDc@_AR" +
                "Y[G_An@mDaBUqAT]i@gDwA_@FeA|Au@b@sEx@iBk@w@j@wA?cAs@?S`B{BCaEYc@gAMcA|AcE}CgBZoAsBo@MeDUwMx@_C[o@]o@_AiAsDsAcBOwCiBoE?qEeAy@g@uAuA\\_CeBg@EiAZgCnEeAj@}" +
                "J|AmCUuBZu@c@qA`A_EbBsALuBnAkGbBaCNoBaCqAZwCq@sAb@aDxBeBT}CyBuBDk@Sy@eBsAdBuBb@{@bBD}Ao@q@]F]v@mAMq@`Ae@DcEcBgB?W]f@qBSc@qFZ{AMeAc@MgANoAYgAgCq@Ic@bAe" +
                "De@sDeAM{Aj@sAk@u@?WgAoBaC}Ai@Wc@r@oCW}AsEoCwC~@}@Mq@i@QLA~@gAEgB{B_AFuFxBiBUyBNoAU{AfAaDx@m@wAo@Te@fA]dDmAj@cBgAuA}HkCc@qCFmCc@uHwCiBnAc@uA}@k@yCUcA[" +
                "}AyBsDkBgBkBeDLk@MYc@QeB\\}C]Mq@oCSGyD|A{Ec@qCLE|AgD]cEb@{AkB]?aBfA{Cq@u@LSE]aAsCSwAgAgAOeAb@kBNo@h@y@hCHfAhBtAHx@yBx@iAzA_Aj@{Cc@kBj@g@Ua@}Ao@k@iE_Aq@" +
                "jBu@~@oBjB{@\\wEp@aBGQME_Au@h@oB?_Ax@e@nA_Ab@oCG_Ax@e@bByBNwAb@eAUa@h@iAF_Ax@o@c@`@mDkDuAe@FeAx@s@lAUdF_AfAqAb@cCF}AnAiF~BcE[iAFiCs@uB\\mAk@yDUwCqBKUNk@" +
                "vASV]G[wEiCOc@DkBu@TmA|AaAZqGi@wCuAgCGcCgAwCc@w@k@u@uAi@MqBx@a@?Wq@vAmFk@aCyAkBkEk@w@mAkA]eA\\u@~@WfABjBa@LyBmAeAUuI]oD\\_AfAg@LeDG{Dj@_Aj@iBLoAp@cCEg@U" +
                "u@eBa@Es@RoA_Cq@Uk@sDk@c@aBMkCRoAE_GiCqEj@cAG{Bw@u@k@Sq@iFGoBc@cDiEeBuAiCi@S]l@kBSUkH}C]c@k@?_@U}A}Ey@c@yJ}AmAcBmBb@}@aAqB_AgB]mAFcCkDgEeBsC?iEgC_@}AB" +
                "}AzAgCXoAAq@oBy@}@mA]cEc@uA@}AOEiADqCw@y@Dw@\\}RvNyDp@_DGsCc@eAy@sD{FeAS_Y`EcCjBsCL][}BbBsCFyNsDiAwADkBWmAY]g@?eDvCkBGgA`A_ALE~@u@nAyBx@mAM{DeBqCq@E[z@" +
                "y@_GkBSc@NkBgCeBeA[iTct@q@cBy@k@o}@mSeJfJ",
            "~~iB~`eCaeCUbPyRxJkDkDrFnExIlFx@nEmZdO{FrKiP~@oHlC\\lTeq@nLwPhJag@?{j@nPtLsAhEjD`L{BbBMhNlCx@|Cp[eHfc@aFlnAdBp@RbKiClF",
            "r{iB~w{B?wCjDtHuBT`DrOyBN?xB|FpRmChG}BuCVcIcCh@fC{H{Ck@n@u\\",
        ),
        "CL" to listOf(
            "dea@lwfCxCEhAUtGqGxAq@zEMxBs@WmAx@y@~@wCHmAMq@^UtALrB`C|A]|AmAtAGrAc@|C?~CuAtFL`BUbC_Az@TrFyBnARlAx@j@y@fEcBxA{DhEkFrBgAz@{BtCwEhAgAf@MhAxBtIlFnCvC|@M" +
                "dC_D|@qBtDc@|Ah@~B\\RTA~BdAtF`@Zd@Eb@y@LaAzCFdEcBfA|Ct@Tz@GrBgAjAuAzAqEzBgE`@?zCbDn@N~F?rAc@Zk@Tk@J}C\\[fSaLvA[dNDdAMtEyBvCk@dJ[pDqEzAw@j@GdAj@pCwAhEb@j" +
                "D{AlC]nB_ApI~@lEE\\ULuAhAy@RaAPsHGoCmCaUdJgJn}@lSx@j@p@bBhTbt@dAZfCdBOjBRb@~FjB{@x@DZpCp@zDdBlALxBy@t@oAD_A~@MfAaAjBFdDwCf@?X\\VlAEjBhAvAxNrDrCG|BcB\\ZrC" +
                "MbCkB~XaEdARrDzFdAx@rCb@~CFxDq@|RwNv@]x@EpCv@hAENDA|Ab@tA\\bE|@lAnBx@@p@YnA{AfCC|A^|AhEfCrC?fEdBbCjDlAGfB\\pB~@|@`AlBc@lAbBxJ|Ax@b@|A|E^Tj@?\\b@jH|CRTm@j" +
                "BR\\hCh@dBtAbDhEnBb@hFFRp@t@j@zBv@bAFpEk@~FhCnADjCS`BLj@b@j@rDp@TnA~Br@S`@Dt@dBf@TbCDnAq@hBM~@k@zDk@dDFf@M~@gAnD]tI\\dATxBlA`@MCkBVgAt@_AdA]jA\\v@lAjEj@x" +
                "AjBj@`CwAlFVp@`@?pBy@h@Lt@tAv@j@vCb@bCfAfCFvCtApGh@`A[lA}At@UEjBNb@vEhCFZW\\wAROj@JTvCpBxDTlAj@tB]hCr@hAGbEZhF_C|AoAbCGpAc@~@gATeFr@mAdAy@d@GjDtAa@lDn@" +
                "b@~@y@hAG`@i@dATvAc@xBOd@cB~@y@nCF~@c@d@oA~@y@nB?t@i@D~@PL`BFvEq@z@]nBkBt@_Ap@kBhE~@n@j@`@|Af@TjBk@zCb@~@k@hA{AxBy@Iy@iBuAIgAx@iCn@i@jBOdAc@fANvAfArCR" +
                "\\`ARDt@MzCp@`BgA\\?zAjBbEc@fD\\D}ApCMzEb@xD}ARFp@nC\\L]|CPdBXb@j@LdDMfBjBrDjB|AxBbAZxCT|@j@b@tAhBoAtHvClCb@pCGjCb@tA|HbBfAlAk@\\eDd@gAn@Ul@vA`Dy@zAgAnATxB" +
                "OhBTtFyB~@GfBzBfAD@_APMp@h@|@LvC_ArEnCV|As@nCVb@|Ah@nB`CVfAt@?rAj@zAk@dALd@rDcAdDHb@fCp@XfAOnALfAdAb@zALpF[Rb@g@pBV\\fB?bEbBd@Ep@aAlAL\\w@\\Gn@p@E|Az@cBt" +
                "Bc@rAeBx@dBj@RtBE|CxBdBU`DyBrAc@vCp@pA[nB`C`COjGcBtBoArAM~DcBpAaAt@b@tB[lCT|J}AdAk@fCoEhA[f@D~BdBtA]f@tAdAx@?pEhBnENvCrAbBhArDn@~@n@\\~BZvMy@dDTn@LnArB" +
                "fB[bE|CbA}AfALXb@B`EaBzB?RbAr@vA?v@k@hBj@rEy@t@c@dA}A^GfDvA\\h@pAU`BTo@lDF~@XZ~@ShDb@lD_DB[a@q@Lc@dAU`EjBMfClG`Cz@[hAD|@j@rCdDtEgAdCeBvAc@xBb@pBc@xD\\z@" +
                "p@jCc@jF~@hCq@vCLjB_A`@LlA`Cz@?|BsBlCS`DaClCc@|ADzAmAfBGdAfAh@hEhAbBSr@qAv@C`Ah@x@fBh@bC`Cp@Lr@UhAcBb@UjBb@rBmARDlA|Ct@j@dAL~@c@~@T~Bk@~GMlGfAvAi@dAaA" +
                "t@uA^uATgHx@yDx@s@dA\\jCMTRKvAj@`ExATr@v@rA?N\\Zc@MaAVgA\\Sj@?p@h@\\MHoCrBkDhCUZLXZx@~Cz@Z`@GLc@SuApBL|@{AdCkBbARpErDtAbE`EkBb@?x@p@d@DtAw@d@Lp@jBd@Gt@mAS" +
                "mDNuQr@cMp@oAzA[~@aAb@?j@LR\\FtAj@p@fBp@dBMjALx@r@d@~@HnAQtAoAtCQvAjAhGs@`GBr@~@tABp@gAbKHr@j@ZjB[dBL\\MBaCvAmFi@wEZoA~@mAHeFt@aAjFgCfAoAbBkDrBuA~@OpC~C" +
                "hAjFz@Mx@i@\\G\\Tf@lAB~EZvC\\fAl@Zj@k@~AnAdAFVOx@j@`AU`@y@d@SvAZt@k@t@}C`BmAhAUjDvEnB|Al@nG^TnCiGh@c@v@MhDDfJ}C`B\\pCc@z@L~ArDbBpBVhEZ\\RDj@c@v@b@tCb@bBkBt" +
                "AdDf@Lb@i@pAsDj@k@jBUp@b@V`AiAjFb@\\jBc@`@Tr@b@~DdFVfAI|CVtAl@`An@Lp@eBlEr@dH|EpEtAxBvA~@Ot@q@f@_A\\sB\\c@bA[VuAzGgArCb@|AaAZLD\\EjBjB`CXxBhAdDvBfAbBOjBi@" +
                "tEMhCZnC|ClCvE|@|Jp@nAhCfCj@ZpAFdCvCr@Rl@?h@i@NaCd@tAb@FFpRRZpBSp@h@t@rB`@T~AOjAvAx@U`BkBf@G`Bx@^MdCwCt@?n@b@hAjB|ALhAx@zAoC~@i@pCjBz@Lt@UzCsFp@{BnBuA" +
                "bCy@vBFdHc@jCgCrCGbAUf@gAWsDuDeHeBgHhB{DCuAgBgC[uAd@uFv@eD|D|AxDkDxFD|ATj@b@LtAhChCjBq@pBwEZ]X?fCxB|CF`Bx@fA?|AnCz@p@j@c@P}C\\k@pC[f@]|A{HlAoCfCsDh@k@x" +
                "@SrCb@h@eB`@syBxFg\\HcPrAyKjBeHz@{MfAqI|AG_H`p@jCzM`Fp@`H~IwAxIxM`i@aCN~CvIa@jIzB{FbGlH`C}ChXnJ~KkBdI~@nF~NgB`Y}FdMMjMsPzTqDaAwCqGp@uJdFMfBlHUeH}@wCaHF" +
                "k@kInLaC`FvL}AoLwPeB_EoUsKmJK}CsEbBMfJyC|AlE?dJt^bFfF_ErOrAc@LlQSkK`F_J`@xTtB{FZrF~D[aBzFtLqPJjI_D|JwClAhB`AiBZeHhWkDnELqTbGiNeBk@eCpEe@yGaBpPoDsBLdBs" +
                "JbBcGaPbC{D|DnEqC{FxB{HwK{OrAkRaBkViDzD_Bra@TrK`GxDyBbGiD}H`BfJkB~PtKbGkFqIbCgHxJjTfByB`Ip@tAbIcDfApDj@yDxMyCsFt@oC_CgAgEnUMuSwCnCaDuHgDy@NmFq@fFmAs@~" +
                "@_LeAdOyBbBbCnAdCwCzE~E_GrFtDF`FtLcAdDeD{FaAdFwF{JmBb@HlHkEqEyAdBiCaAeJtHxHmJa@eDiAx@pDeKeFaEsAaLzCMzDrDcBeDlCaGqK_FxGbG_AxBiED_GeHfBeFlCb@bIsIhF`CxEt" +
                "SsA_LrAsKcBdFeDwG_Fy@qHfJsDj@{@kKyDlA}AuAgK|LeBzMuFbIrCxIPaLhEtA{CwEjCcKlEsDz@gH`BLxB|HmGvYcEbGnEsB~CeM{A~Er@~@?}CzBU|A|HqB{MhAcB`D|LnH|CmZbI`_@{D{FbP" +
                "gMrBvK_MuO|J{BaG@bKnD`CoDxD_BaE[nJqDeDUzDoFp@YuFpMqKaFMe@jBwB{BHnCyKfFmAs@`DuCoGTk@tCnFvE}F~G~DLg@hEiFp@gFcDfDrFeExBcCoEQ}L`E{FgGtCOqGo@|A}F[BuQuFvN_H" +
                "cIzEbKdN`C~BvLuBdDeBaC`@jDyFlDyAgA{C`Ea@mD|FcDwEh@tB{OkFvNuBeFvCzMoBfCoFoA|DnCClDyB`EaBkBcCfLcDsF~@gCoBURgHzAqBnAfAnDcGiAoCbCsOkDlHGhIaL|JsBaE~G{VsBTu" +
                "@~EoCcG}Bx@vEbGwD~P_Dp@}CyPx@~L{E~@yDsO|CaAuBeD|LgL{BoAkCrIqFh@_AhLuC~@_I}AnDkMwCvG}JrBeBiLg@dMhGi@vCfCYjD|D{AxLnCuGxKmKeBsHbEeEqEiAnCwE?gCaCf@qRWpNkF" +
                "xDqGqKvF{KiHfAiAoGyBpTwAaGx@bIuFzAy@zFyDhC{BuAfBjFwCnAwA_FnBcIjLeH_NnE`AaYnC]eCwE`D`Aj@sKfFuAsCoC|AiGwGoCdDxDmAvEwG|HkDZ`DgHp@oPqA|NgDfA]hEoBgCcCfJ{Fa" +
                "CoDjBxBpBdA{AtHtAxBvGiCtHX|\\kBfJcDkB`@uFwA~CmCwCjBgAaBeD`DsDzBpGm@uH`DsF{C`EYqIcAlFk@aLk@`EgBeD~BpNkFdHcAyB]pGiLyK[gHbGaC{GF_@iExCuAkDb@WfC_GeFyB`LoCp" +
                "BcCcDnAxDoD|AmBfStBwEIzHhC`AL{M|AtAsHp`@wEfCyF_H}CM`KzOjCnWhDfAkDsD\\kFxBjBHsDfDzAFkD~B`CNzHgKxG{H{BeFiPwAb@uBoEdAaCmEc@rAyIw@vEcE}ApBcIqBx@iCgC`C_FeEt" +
                "A_DkFqDp@_G}CjF}JnDLiDaCqFxBo@eQzAiCtArD`BiGtCvEp@eDrEdDoAsDiF_A`DwCnDjBpExR_ClHnCeHmCgQfGp@f@kMsGxI{BqGvD_FjDF~MnLrAeFoEmDdA}A}E?sFwNYvC_FoAgHgJDlDfQ" +
                "|NuLgC}FtAcPeO{@oLeBfH|H|N}RoC}AoChAmAwC]f@gCkBDoAgEjHsM_AcIuInY|@dK_D?kB_HyHxDoAoPyJqWmL}AmAcDgIG`IbGqGfLuBFqBfNmEkBbBhCwAxDuDsDr@kDkEp@iL{FfA}J_Gr@r" +
                "CzAq@nHsFyGg@lFyFjDaHq@cDyIoGj@_DgCxBkGsI\\}HlFcMs@y@aGzByIoPbR_EwNbOyIoHxBcBgCmAfCeBkBg@zBoHs@lAbPmElH{JaNsCsTeAvAoMwASnAfQjDvAnJeIfHyBtJlEhI|EcBrB|C`" +
                "BlVkBfNcFyBw@_HcEqBpDjFcAnJe_@vGuD?wAkDgBnAyHeDmA~@uFeFoFrBsNeB_CuC{GjBmG_OfC}C{Kx@iPoJaM[x@fAyj@hPi\\sBySxKoF\\sEmDcHdD_KoCnDeHeDwNkSaCuB`CmAwCsG[fF}AW" +
                "eD{I?IsBwMoEiRq@_LwLwK`CwCmFaOaGgFsIoMuAcMaG}NOaByB_KnAaWwL_DqGyH{AsEbDiG_AoKjDeEcKsLc@oFiEcGx@iHgC_KnG_RuA}k@jIwa@|AiVwChAsFiFoCZ}AoJZ}EaGoHjB_Sy@iKf" +
                "J_PfAqO}LiEZqI{FqR[qYqG{A{Fg[bByIyIuFfAuFyDgUaAiBgCiAbBqS{AaHnEyKoEmERaJqKir@vGem@kD_LwEwEvEzBtA]rDo[gCcBsB|C}CsIcGs_AoEg[iGeY|E{CuAqFjD_[i@gEyBc`@b@s" +
                "GxD_CuAqMrDa`@fCoSkBwErDUq@IcBRwEIeB{AaE]wC[[sEwEgIeDiA?oB`AgDZiCx@uAMaAaAHsDQuAw@}AoF{F",
            "|_jBfaeCjB?bARwEbPjF}JxApW{Ff`@wFgApCjBwCfAdF\\oDtA|DfANhE{GpBxHr@\\hEkCOdC~CM~GkHaCdHlFqBnLzBfJ_CfC}CwPaCsDg@fApGfSiAvE}@gHSpIpEdDaIwCm@~E~B[o@jBjCtCs@" +
                "~EcBaE[~BaDq@]dF`BSXtCt@uC`DlH{DLzBrDiCy@ItAvCjBqB?MhEzB|JsAfAyAsDD~EcCDHaCyB`ArF}QyBvCfAcIwCvEGfHgBRa@gE`FwJcAgCu@vEaBGrB_L}@iCu@~Eu@iCpGaPsCjBbAyIcG" +
                "k@o@mHn@}JlDlFxIfAaBq@`BoEqExBqE_FrJ}S}CjB`BwIyErQcIfHUrOaDjBXuCeD|ErRup@qByBaBrF_CkIfI{HbDLc@aElCU{C_AkKjFjAqIxFuHkCfA{@oCrFaPzH|JtBoAkHwEzAiEyFUk@qI" +
                "{Rb_A{QrIqC}AoLso@mCuA_EfA`Fbt@sE`N{Tq@wAqEdDj@R{DaBwEiEuA{AbG`B|CgFc@_A~GcAuQhFoL{KaSsF\\iCuJlMkPmGoUtDmH`eCT[nCx@gC",
            "vskB|xcCbA`AX}AhAdFgFjBXpGgDoAcApNeDjFjB[oAjKlC_AV`EaE`Ew@gLi@pBu@cBvAfLuJqIvCnJiFnGfETsFvEfAjKLmHvBk@LhLhCc@ZgJnAx@TiCtBxBXiIpCp@y@zHcEvAlEnCeDZ]nCcA" +
                "{FkBnWaAuLi@hE}CcIjDjTeAtCkBeDi@vJgD_Hk@uQ`FGuFkByD}bAtFwEa@vEfCfC}AzDhCgAf@xBmGhYpANrKct@`BfQoAfNjBmJ`AtAaAuH|C{QpBx@LmFtBtAbCiGbA~@",
            "x{jBvqcCQ_HeCzHbBzMaNbBX~GmC\\Pg`AhIqN`EfAfFnJeAfJoBy@wA|C`@vEpCfAa@zM",
            "tqjBnhhCz@y@\\nCaB~C|Av@fAuC|ArFkBtAtBTwEgAoB|CpCzFiCTQpPkBsDu@zDHc[eA~@qAiNlExIP`Lp@gZlA|AZ}A",
            "fljB~ogCuAzAUwEmBnCzBqKiCxB]}Av@gLnB?aBmFnBkM|Cfe@FvGuA[",
            "`hjBnsiCHpImA}A{@xIpDnCgBc@nAfC{BrBeBkBFaNnAoL|AgAPnC",
            "~rhB~{jCgGc@rAaEaBkBrFaCkD??yB|KgFcEuAhCi@gDwAn@aEvE|AiAsBrE[pB`C_AhEhAoCzAv@gB`CrAx@qClHeC_HDjK}A`A_AoCwAtAz@xDbG`AoAjB}A}AjBnCmC|CkDgC",
            "tzhB`tkCiCvEi@eDmBxB\\lF_HfAjBcKcGmFfCeFjBh@{CqBx@yGnCxGY{DbChClAgFrC~EyHnJzEaAbFyIhBzF|AmAYzHoDeDu@~E",
            "vugBlrhCdPGzGwE~@`E{ElM`FiExHy@wEpPkDxBoJ?j@iPgIvEwGaJdBcD",
            "vrhB~slCgBvEzExKqArI{BqNwCrD}DyKZrFgAuAj@dDqAk@lBvLyBbBpF|AhBgCbBxB_CfLwCoCgBvCuByBwApBs@_ClApTkBoEoD`GcBgJtDwIRkR]bG_CkBbBjMyCF_DzHhBkT{E`EeAqGvEgAmD" +
                "Th@iExNw@iFiC}EtA~B{FvHkBWcBwFtAjAaLtB_CnAjDfC_AkB_DzEsM|C~E_AvGbC{A[tCdBcBj@bB`BiEp@fFyB|CxDZ",
            "jcgBp~mCdBiE_@`LmCnEfAbIu@kDg@bDeD`AcGzO|AxKeCbIxAUZ|CaGrDyA|JmCq@_E~IcAuCjH}QrAfAbA{Ad@aUfJsVmDMrKqEcGqBbE_HpAbB|A{H",
            "z|eB|eoCJdFyEwEjBpGmE_FxHvNoFxBqEaNMrDyAGs@{Q`DcBjC|EnCmAtCrD",
            "lieBbzpCqAvG_IlDnBiUfHdBE|C",
            "zieBtwoCaDrFsDmAj@iE{BdFJuC_C`PwAsFzLsTtDxI",
            "t|dBx}nClB[qMvW?}AcDbBhGiR|FwC",
            "jgdBfkpCuGhCbGwSfA|AHsFnC`EoE`N",
            "dqdBrgqCbFtCwBc@|AhCgCoAkBzDmBiEIfCuE}C~ByDsAaAqKzDc@yBrAeDtFc@vLzF",
            "x`dBlloCtBnCiEdM}DqIcCRtKwG",
            "dgcB|oqCbDMxBhE}AtArGc@~BxIwD?{AsD{EgAwC~@eA{DbEj@kCoA`AkD",
            "picBd~pCrBtAv@`NwF}LXhIiGwInA{MVnClEeDbAdBiFxDjDdB",
            "hqbBbhpCrETyD|CzEnN{Bp@cAgC]zDfDpBw@xBuCkBm@zFcCyBnAiPoAuAiApB}@cDqDfEfFeO`DfAnBcB",
            "xebBvhqCiCbBf@}EqCjBOcEpGsD?`CpByBiAsBbC`AQrD{@lHu@wCu@dB",
            "|raBlvqClElDiAhGvBwC`Ib@e@xIuDkBo@pEqBuH_E|E?kT",
            "bhbBjcpCqKzOqE{HkBvNcBuF~@qIxL_Ho@tJ`GgNbCb@yBnC|AlA",
            "`faB`qqCfHnJu@fEwEaG|BdOsLkD\\wEpBnCjAuHmFsBYnJkD`Ea@iNlEoEgBmD`FpEyB{OpDTtCjM",
            "|e`BnjrCrDpIwETmAeFaDfE_DwEhBmHlQyImCdD`CLmAhCwGp@lBdD",
            "fz~AnhqCxK`AeFrFL~GqAeDXdFuFwEjB}L",
            "|d_BlqrCqAhEoLgSbCfAz@kD~Ax@fBrDeBR`G~Ca@~B",
            "jv~Az{qCtBfAoFrFjDzFg@fAcCaCdAbGyCrB{CgFRoCbCvA}CmFjBx@dAaCeCh@XoChHyD",
            "ve`B|zqCuGbEyC{BMdDoByBd@|C{KzFq@}CxLoLsJtHyB]dFoLsCbEl@wCuBwCwBjBdIkKyNgAMkB_EnH?qGqBLhA~GgC[u@xBaB_H|@vGsB|AZmFoBhC}DsRjBuCrFZiHsDdKb@xAkDdDjBtDiCtK" +
                "[fKzDhCgAxFfEyDaEhA}CnDGB~ErAiE~Db@]nCrCcB_ApGdDwCtBjM}BrD{B_JErMsBq@q@cIM|EiC_CdAnEuFtALuCmCzAn@mJqE~IoBoEpAoAqIaEx@jIxA{BjFdK{BtAzErBjDaAgAqBjEfCtAy" +
                "BpAdDpCgA}FzJ",
            "py}A`crCzBTjDpKoA`CeBiIt@zHkBvC}GiCWmOxF[",
            "l{}A`opCdDb@x@zDwDhWeEfAaFuJzDaC_AaC}E`EoLuC`JsBrCaEpArDrAiClEMtBgCmAaA",
            "ri}AnxqCiAoAaBlD_HbB\\aNvDiLnJnAfDtJaHbG",
            "d`~AxwqC|AvCiCjBaQlA`BzM_EaLf@jKuF_Fx@vEuITkAgLpWmH~DqErD[zB|C",
            "vx|Al_rCkGoEcDsVzHUhArBbEwEoFfStAtL",
            "bs|A|ipCg@rDoDyG|AeFmBdD[uA|C}\\bCh@RrD}AFbCnWwAbE",
            "|mxA`_qCpAoA`JdD|CtFSrHeCTy@eM[~Lg@eBqD|CjBcMuC|Ct@oCsCqG",
            "hixApopCmPeDpAgHfJ_AjEjKwA`C",
            "xvwAb{nCvCeDhFx@MfCfCgCzBfC}EpG_AwCcEx@uCoE",
            "dlwA~doCdCmAd@bMy@lFmCfAaBaEbCeDEcI",
            "zhwAd_oClCfAkA|LuExDx@tFuBtAiDwC{@cRvGiI|Cx@",
            "~wvA|`pC}CwEjDqNvC|U{@dDiByD",
            "hdvApkoC`CkB~EvWuB`EsAeBe@bEuB]o@iGr@cT",
            "fgvAtznCz@iCfAbIsDzDsCq@cAyGzCkBjB`A",
            "vavAhinCdBwGaEnAFgHcAvEsCFy@_DvCaGeDjBoAmDvCuCrCjBsCwEpDmHzErDeApIvE_HhM`YgFnHk@kKWlJeHvCkBmD",
            "`psA|dpCwAnCkL_JsSiEiOxBe`@mJ_EpBk@eHtBk@^hEtAeMwD}CG{FrAyBbEtChFiGjBrB|CmFdDMvC~PbEh@tBuCj@vGwCTpBxB|D[~JkRvCTEjKdJuJErDbBuF`@~PlNwEGbG|B|AsBdDfArHoF" +
                "vN",
        ),
        "UY" to listOf(
            "x{`AfggBzDxDfM`CvKvLvFL~D`LhJvIb@~E_Ec@y@rDh@cB~A~BzCmApO|g@kDhERjK_ElFeAvR|Ix[_CvCx@|C}BvEyBuA}Ef^wLhPh@zj@ia@fa@gVfAkNmDoH\\qBeMoJsDyEdDgUfCmGaE{@M}@" +
                "RcE~CgBs@eD[sCZeBvAg@OiAuAo@yD]UsHyBwAOyAN}CjD}@UyAoCiDq@o@y@aB_AkCLwA[gCwA}AN_CbBe@Mg@yBDs@g@c@kF?iDr@eExBmADcCmAuHkK_Ak@mAMcCb@SM?k@j@q@fBk@`@w@I{Dz" +
                "@uAu@}Ah@sBa@q@`@q@K_Ag@y@y@k@mBU_Ai@wAkBNoAWq@KsBT{AKwCj@gAhAy@nC{FdBUd@kB~B_CrAoCfCkBnEsIbA_Az@[t@oA~CkBxAaCvBi@xCp@jGL\\U?yD[oCyBeDcBc@W]D_CS]yC?e@m" +
                "AHc@x@y@v@kBlH}HhC[x@uAtDeB~@uC|AaCEy@aB_AE]`EkD^uAdAgAd@uAl@oLrBoA`BgCdAc@pA?z@]nHuJjDcG_AqBPoAnAmAR{Bj@uA|B}A`AgE`BOrBw@~BeBbGy@xDcDtBmDnBqBvAgF?_Aj" +
                "AeDvCuCd@DhAdBvAlAfC`EnC\\VTxDzH~@x@pCp@zLq@jIp@pD?pAq@CsBjBuAA_A",
        ),
        "BR" to listOf(
            "l}y@xooB[aCq@uAqEyDqBmDkGc@aA[k@y@]uAWwEeD{D}AmAgA]yFeH{@Ue@k@}A[aBeD}CgAuA?}AgAcBgCqAmFe@]wBEmAc@gAiCeAi@iDM_@U_@aCg@gA_E}CmAaCo@c@sC?]U}@wEuBMw@T_Aa" +
                "Cf@wElAc@Ik@s@c@}A[iAp@_A|Cs@N_@s@e@_CeB{Bw@c@Di@n@M@k@eC}AI[Vy@Mk@kBkBiBSOoAeAM[c@HkBuByBMk@t@sBw@MQUI_AVoASEk@ZqAtAMc@`@kBEq@qAcBKk@wCc@mAFWkBcCc@c@" +
                "k@G[r@D\\i@[eBB_AS[k@?]Uj@]Wq@}BgAFc@~@y@y@yDeAZWEG]FqBrA]?Uu@c@_AFbAoA?i@qAq@Oy@y@?wEkB\\k@j@?Py@GgAoCuCo@UBuAkA?IUh@uAaBq@vAwAMSq@Ua@Ti@s@mBEQy@yFyB_G" +
                "h@Ej@cAMs@x@SGSq@c@MuCDgBc@{@Te@k@uFTiFaCoANyD~BcE`AcCfCsHFiAZiA`AiAOiAT_Aj@p@pB_Cb@q@`AJlAk@r@~ALMh@e@\\c@?sB]Hb@bAfAEdBbBq@EjBf@RsAx@E\\@p@x@p@MnAZZz@" +
                "Fr@~@z@GX\\}ATa@Zc@fADj@eAZ?jBeBMiAZkBFqCgAaDoCgDaAu@gAe@MwCfAeA?oLqBmBgAsG}AcAGcE\\sGoCy@?kBh@sA`AiDb@_AOeCcDcCrFgDvC}DjKpApBrAbG~@`C`BbBf@hE?xBt@xBDfA" +
                "q@pEIxBW~@k@j@u@T_KZ}Bj@iCxBsGZoBy@}@?_BnAk@L_Dq@eDp@w@nAkBM_DzAgBMwCp@iA?yDmAcAT_AUk@DWN{@fCu@p@gCp@yETmAdB}BbBt@ZSb@MzBm@zARr@WtJ{DhGcAp@yBp@Wr@VnCZ" +
                "v@tDzB|AnCp@OEb@iA`AMb@bAp@MTRtAITzAbBGj@kBp@t@TO|Ag@DJTEvE{@fCH|As@\\t@pBUxB\\NSfAHR_A~CNzAa@x@HnCW\\wBp@GTPp@CjD\\?LTCx@\\x@k@v@L`ASfAy@h@]r@mA?iCs@yBgAk" +
                "Bx@uBi@iALcC}AcC|AuBy@a@x@kALoBc@_EgCs@O]x@g@b@g@FwBsBsA[}AGsDj@{BgAk@D]b@b@F?Lm@j@u@|AWDWU_AcBe@?q@x@WjB_AaAk@cBmCxBHx@fALBTe@ZsAM}@b@eA?uBb@{A?y@c@c" +
                "@?o@jBaAnAqAZkBMa@TEb@Xb@Wb@c@La@MWoA_Ap@C\\a@Dg@qBu@k@Sy@sAw@WoAu@q@NoASq@wAgA}LdOu@L_i@{SSc@EkBuFZWbB{g@oLUSKsDi@?ULAlAk@nAmJjDuHrDEw@a@G{A~@wAEu@tA_" +
                "Ab@qFFk@R[\\WlAVdBClAk@`CaAtAy@zBy@p@a@bBuBtAO`Au@fAMtAg@fAy@b@_GLmAb@mE\\{@b@eBR{A[yHx@cCq@wEiEiAUkBb@_Ay@cELOTCtAlAx@XtAmBtbBShEwAb@aVp@kVnA}SvPyAjBGi" +
                "RUGm[j@k@R_AdB_Ab@SaA_JjB_@N}B~B}CEgAb@yAG[Mu@}AmE_AMb@m@D_BnAcEj@_AnEq@b@k@rBeFlHw@fCk@p@e@zFg@b@eBNf@nCfAv@HhE_A`EdB~EH|AU|A_AtAV`Ef@tAOb@RdDgDfAo@n" +
                "A}AzAg@nAaAj@cDrDgEDEp@y@`An@Dk@fAj@~CQh@Vp@I|A]tA]FqAtACdDiAjDiANy@fAd@fABfAJRd@FQb@u@x@m@L]nAsD~BVr@[~@eCp@gAnAk@UeC~@e@zBZ~@`@LDp@~@fAFdDcC~Ea@L]p@" +
                "_Bj@_@tCcCbEa@zHV|A~B|ARv@g@`AXbBy@j@AxBa@Zz@r@}AnCBh@p@nAET}@RI\\H`Cg@~@oBtAa@fAa@FwBq@uAD]j@Ab@J?m@fAG|AeAnCk@h@_AMk@TLb@dALCp@q@EcA~@kBj@]zANr@w@hGy" +
                "@b@c@?qAc@g@~@}@T{@GsCx@}@|A_A?Vj@lCb@_AtAuBLs@[q@La@y@m@x@Mp@kBG[Nk@~@RfAw@x@kD~@e@?wAq@_A|Ae@Tm@DgAy@oAfAo@?cC_CmBRuAmAg@Gc@\\mDDsAtASnAcEc@yAFwAbBaC" +
                "MaAZy@M{@ZIq@_@[sAq@YRqAc@g@[a@gAqCk@eAi@_NbBoAEmDaA]FeAfA_D~@m@p@IjBfBzB`Bp@d@~@dA\\SzAiA|AHfAmAEZxBkAb@hBb@@Tw@b@l@p@SjDhAdDm@rBHb@`@RWb@LrB`A`CZ`EhA" +
                "|CC|Cn@bGhAb@|A~EjE`GfIbIp@|ALtAz@b@L\\[nCH~B`@b@j@M\\TPvClCzAbBlFpCrBdAtAbCb@x@b@N~@Kj@{AnCHbK|AhCbCfA~CnChEjBbAlAV`CjAdB?bB`@rBdB|Cx@bI_@ToADqC_Aa@|Ad" +
                "@fEYdB@lAeArDW`Lg@hE`@fC?~EX~GM~@{@rBQfHrF`Nn@rDDbBOdBo@|AcE`EHh@fClDmgAGcB[k@y@Hk@wC_AgAb@mAtAiCj@?sBeAT[k@]NMc@YOa@?g@[[Fd@|C|CtCfBlDjBpBr@dBxBtA`Ab" +
                "B`Bx@tBfHzCbB\\dBlAjB]lAx@dBCjq@mA[mA?oAk@eD~@sAnCmAToB[eCtAgCL?`A}A~BIzFiAhEIj@NZWb@m@tFGdXkDwC{CcBk@kBkAMaBsBaBUgE\\sAv@eB`CyJtFk@|Cy@lAmC|AgDMe@L_@j@" +
                "M~@qAfAmBzDmDh@{BvAsCGwFfCiA~CeAfAcCRVcBg@_AmAUmATq@v@UnA_ArBoG`Go@tAa@Ng@}AuCy@wDnA^_DeA}CEeDUc@g@S}Ch@sF|C}G{AqCOiAkBaB_AmE{HeF_Hc@qGe@gAiCeBkDi@uDf" +
                "AcEZkBdBkCLmK{D_AgAsGoEsBk@uDc@}D\\yDoAuBUsAy@wCFaBj@YGa@sBo@EHq@OoAcAuANoAEaCeBw@Yy@iAoAWcBwAc@Eq@o@oAmC[WUSuAg@UEeD}D_HuBgALgA}@kB_CoC]wEk@[\\}A]oAt@g" +
                "AIi@o@y@h@De@{AH}AiAc@Qy@IsDn@q@o@aAH[YU_A?[[A}Az@y@}AuAhAq@Bc@u@k@Uq@j@cBa@k@i@GhAgAiDoCaBq@Yy@_BFaAyB\\sDQ]oAc@Mc@F[|A?t@}A{Ac@Oc@L[v@MLUiAkBSaAL_At@" +
                "gAy@c@DUt@i@vCLhByBHs@jAq@oCcBWoANc@|BgARmAaBeBq@Uy@Fy}Dib@}ItAcPtJsD}AmFfAyUb[wm@[}BgZcDwGbFoJ_A{H_CjBqHoAuIpGg@hb@qg@F_CqRfB}JAgiAwEdFsJkDzMcIfAqEyW" +
                "o^xYcRh`@_A}AaLz\\{c@XoHeNgWOoHnF}CvIhCnAaCgO}JY{FuKaC}GuQj@wEeO_SvGsB_OeO}SaEa@gL{FkIaByKoO}AqBni@eNcBsXdMo\\k@sVtZwMpIsCi@f@sD`H_FIcY`NiG_C}UxDcIeFkDR" +
                "oCnUaUlAwEgEyG}MnAoG}AEmJoDk@qB_FxDaPkCmFTgHmEeHUkKwGoAyAaLqCj@YcT{I_DwCgJkI{FyLvC{@vCt@gQyD{Ml@}CrJmHxSbBhKzFtAwPnEuJlIjBrPiLbN|HvE~IbMuAbTtHfSp@|SaE" +
                "~DcIbXb@j@_FbD`AfAcGzSgQrC_QrFwIqDiEXaJwIMeB{F}EgCfDgQwGuAgBiYyOiNx@}CqCiGlE{DzAyKiCgSxEa\\kBaE}IFcK|LcP_JhGqNaAgSaDyB[oLgDcI`Cb@`EaES}HhGc@CsD~EoGlEkT" +
                "aOeVnB]bCuLmEuJbEwElB~@?yTiRoSkg@sMyEaGal@uZuBiEgK_FbRoGkS|EsJ_AhPgQh_@}AuLmA_@sBt^\\hTwC|t@cTR|EtDU_CgEz@{B`QmHEwPbEmMxXgClDrO|AmOhErDcAlBtZhY|]bTXpGx" +
                "JtHzAhN`BwClUrKjAzFt@}A`NfJfM?xHnLbIL~BbGqBvIxNf\\eDwYbJc@IsBs[kx@sLoPuDOS{H`HGlCtFlEqGvK?|QkI?dDfDi@rCnCyAxDlEgAwGsM`F_HbBb@sAuApGq@gIqELmHyDcIbCcGlKb" +
                "@sA_AzBuA{KfA~A]aBi@NqGlEeDgFxBgAeF_EkB\\yBzC~@`BkDjDTx_@hInH~GBgCeJgJ_a@aLwTsOcAwEpP~IuBoEgXcPlPeMoHjBqA{HOxIiJ]{B{A|CUd@mDaGgABkByBx@]kBuBnCgAwEmQuC}" +
                "BwCnFwCwEyD`@aCyFL|CkD~ED}CaGcE]pJkD`BoEcC?_@tCuGM?yBrDLsD_FhDmAoB]z@uAbCfAeAoC|C`AhAkBgGaCpKc@wIsDzKk@}JeF|J}AaDy@zAgAxCx@kFyBrAuAaCTToA~EGzDpGkH_S~I" +
                "|AgAwEbEwAwCq@|BcBwE~@{C}CdPxBiCeFzB?mE}ApGcBuHoCjDy@fBjBrBkBwJeDbK`AkB{BvFq@aK}EhF~@qAkBvHG}DiG`HUoFsFbKhGnBeDqMiGlEy@~GpEl@yBbIc@oCiEyDp@cEeDBkDkB]f" +
                "FaEjBjBMkBmIoEjMnCoB}AfAsBuBMbHcBfAbBsAeF~DnECiG{Dq@v@kB|DxBS{FnCrBB}CdDs@fBbGLsFvLjKX`GO{HdGpByAqBnCUyHk@_GqIlIiEtD`AWzH?uAzETxDpGkBgF`WfH|FgCdHbIlEZ" +
                "}UkViXiCdBaCcEFeDwLrHq@bOtQgBcIxEZkFyDzAgAoNgHlDuA_C?{DuHfDEgDwCdAj@Z{FsDGhFeDcCTC}AsAtAXcByCnCuAwCfMik@vEmFEyDdDaAL{JvCk@DuQ_FhCFyI`HmH|A{TxDyD}EnCy@" +
                "sBrA_JsAh@LaP_EuSzB__@da@o}@rPoSf@gJx`@c[zHeOfLcIxEyRdKwEt@wP`FwEvCiN_BfAn@uQoBwP~Cc[fDcG~O{Hh^uHpK]|@zBX_F`IsBlVmAfHeDnLjBaHsD``@k@rAzFdCsFrBj@}BzAdF" +
                "`A]uAnDv@zFcDpGlAcA|CjBcBjOxBts@vU|\\nWt@dDuB_AoBjBxDOnB`CuFpE`HsDeAwCxo@fe@|Ox]~TzMmEpGjI{FpMfJk@nCkHcGkBp@|ALqBnAjDq@lG`E}AjB|CwCzCbEuA{F~b@~P`d@vWhR" +
                "~PlCvIuQEg@lFgG~BlOfFmApByGEbD~BdFoCj@aG~KxIzBsDlEvG|FLqAlDtOtCmEoEfTaAwF~Er@rBxFuH~@|ClI{D\\rDbEw@cCh@wAoEmG~@_AyBpo@pG~_AyGrG_CxpAxTh_@oCtJpG`D~IjS`L" +
                "pXjDjj@uAbMdDbI`NbKbGhRtCeApGtDGCoEdJjD|QzMxBxIte@tQl^eDnQdj@xNzQjIr@dCsBa@aCtClFtHp@}Al_@nAf^kB`EaHaE_EM[bB`DdK|LiEbEhWn@zZiC_F[_QiFhN~AxKzEbGaBpI{Cy" +
                "@\\lDtI~PrELe@}CrDp@qBaEhCkBpDfSiAxDnBtFnBaAjBzBu@tCfDjBzAhLrKOwAla@fC|JhCrDaB{FjFjBlArF_ETeBlDhBfClEgCdNja@jH~CpOj_@rT~WBjFj@iIhEfAtQ~PuFToB{DRzHhC|Ac" +
                "GMvCtAmBlDvCs@XhCpCeD~BrBuFzO`HaArCyTxOxIqApBnBMp@tJRoLjQfApA~GyHzBvM?hGwJrPnCrBoEvCbBpQmAD_F|Bb@cA|A~B|CvGgCxD`E`EgCnCfChLeDbVhC~NzFgF~@q@|CbGc@dCsDv" +
                "Vfc@n_@f\\fVrMjg@zOlc@lXhZvYd[pk@tMfLoL_CwFtCt@wNkB?{@qIgKkIlAkB_Gq@rAuA}BiGaJmDuLEIyGhCmAwAoAsAjBoHU_DuLoDaCuU~@rFkFeAwAmJq@aDvClEpBt@bNnFDyBdF}ESsCfL" +
                "mJbBrLvAxBuFrCc@OaE|EbI|Rb@wGjB?jBvM[TxDxCx@dFuAjBfJrFZvCnSrRtAyD`C|EUvCzHnFx@hCeFfAnEnDj@k@gJhCrDcAeDfEFdFbInt@nWtd@|l@@~@kBtABrBqAp@qD?kIq@{Lp@qCq@_" +
                "Ay@yD{HWUoC]gCaEwAmAiAeBe@EwCtCkAdD?~@wAfFoBpBuBlDyDbDcGx@_CdBsBv@aBNaAfE}B|Ak@tASzBoAlAQnA~@pBkDbGoHtJ{@\\qA?eAb@aBfCsBnAm@nLe@tAeAfA_@tAaEjDD\\`B~@Dx@" +
                "}A`C_AtCuDdBy@tAiCZmH|Hw@jBy@x@Ib@d@lAxC?R\\E~BV\\bBb@xBdDZnC?xD]TkGMyCq@wBh@yA`C_DjBu@nA{@ZcA~@oErIgCjBsAnC_C~Be@jBeBToCzFiAx@k@fAJvCUzAJrBVp@OnAvAjB~@" +
                "h@lBTx@j@f@x@J~@a@p@`@p@i@rBt@|A{@tAHzDa@v@gBj@k@p@",
            "xe@fgbBzDj@~EdOkHgAmF}L|Bk@",
            "je@d~bBfC_A~SdFQxBbJpElOxTf@~GkLuA}HsKiLFuL{FkG{KvFr@uCy@VkBoCTzDuF",
            "`c@zs}AlIfA{BtCzJ{A`GnGdDi@lF~I{BpErGcGpGnAuFzH`@}A~B|Ak@sBbEyDdDdMuG~GvIy@L|AZ{B`AjB}AjGqD~@pHy@AlDuGjD|Lj@fBdF_KtCfM`A}BdMqDp@tFzFkJzFaFk@hONqDlAfEi" +
                "@^bD|@gCx@vEwBjKmD[sNfLySF`DiN{BpBaDwGlBtJ{BtFa]eB|CmA|AgHkBhGyNb@eJmFkDgLlGyk@`@sOqC?yAgJlFyo@jEsBnLzD",
            "fQ|pbBwD`CyJ{DqBgJhC_FfGj@|InNkAdB",
            "jEpi`BiEyDkDiN|DgHjFfFs@bV",
            "uQdv`BmDaW?sDhDaA~DjIbKpG~B~IgDrDd@rKmFjDgDc@MeOyCoC",
            "iNpkaBxCtAwCbEoVoHjRcB`CxB",
            "{XngaBuIkBZoGwCsBnGk@lH`LkBxB",
            "xot@`r}Az@kB~Gx@~MlHmTk@mCoE",
            "bum@|hwAxBv@wC`LsI_HfB}C~DtAhAqB",
        ),
        "PY" to listOf(
            "tlj@rjyBahAmVk]F_D}AwW_QmEcBmTkGe@i@_AeMiRa}AWkx@n`@cx@p@]bCFnDk@~B?dEb@`@EB]~@q@VnA`@Lb@MVc@Yc@Dc@`@UjBLpA[`AoAn@kBb@?x@b@zA?tBc@dA?|@c@rALd@[CUgAMIy" +
                "@lCyBj@bB~@`AVkBp@y@d@?~@bBVTVEt@}Al@k@?Mc@G\\c@j@EzBfArDk@|AFrAZvBrBf@Gf@c@\\y@r@N~DfCnBb@jAM`@y@tBx@bC}AbC|AhAMtBh@jBy@xBfAhCr@lA?\\s@x@i@RgAMaAj@w@]y@" +
                "By@MU]?BkDQq@FUvBq@V]IoC`@y@O{A~@_DISRgA]OTyBu@qBr@]I}Az@gCDwEKUf@EN}Au@UjBq@Fk@{AcBHUSuALUcAq@Lc@hAaADc@q@N}AoCuD{B[w@WoCVs@xBq@bAq@zDiGVuJSs@l@{AL{B" +
                "Rc@u@[|BcBlAeBxEUfCq@t@q@z@gCVOj@E~@TbAUxDlAhA?vCq@fBL~C{AjBLv@oAdDq@~Cp@j@M~AoA|@?nBx@rG[hCyB|Bk@~J[t@Uj@k@V_AHyBp@qEEgAu@yB?yBg@iEaBcB_AaCsAcGqAqB|D" +
                "kKfDwCbCsFdCbD~@NhDc@rAaAjBi@x@?rGnCbE]bAFrG|AlBfAnLpBdA?vCgAd@Lt@fAfD`A`DnCpCfAjBGhA[dBLb@FhBk@\\xB`Fq@hAy@j@?dBp@zBM\\LPvARDpEc@~Bj@`Bq@lAp@nC?rAb@vCZ" +
                "jEzDhCU|AZf@j@Ub@?|Af@lAfD`Ax@h@d@lDpB`C`@LnA]j@FVb@BxBk@jB?p@p@dBH|A^fAdAv@fCN\\R@nC^\\jALZtA\\F~BaA|@\\fBLt@nADp@hDhEsA`EgClAMj@HnCaApGp@|AlAfAt@tC`B?rA" +
                "\\d@h@`DdBJ~@aAxBcElDS~Bb@nCfAdBJfAsC`EYfA^nC`BhEFnEcArBe@`Cq@~@MbBRzFgDjKiCrRRnE[~Ej@zOjAxDkC?g@Ty@nAoA?cAgAMeBSMcAF_Ac@EUj@]E[aAG}AgAW\\u@Gu@eDk@c@E{A" +
                "S]e@Lq@x@k@UBcBW[}@RSmAyC?}@ULcBMOiA\\g@y@aBbBa@FoB[g@c@_Av@iCuA}@MaBL{@aC[?u@vAc@?f@s@sCmAmAaEyDcGY?[|AuBkBW?Mp@Y?u@sBe@c@gBj@]gAsA}AKj@]ZmA_A]aCeAUDu" +
                "Ay@Ui@mAsF]u@b@wA`CeDx@c@~@sDdBiApBuBxBS~E}@b@?nA_AbD]ToBrD?b@hBhCCp@oFhEg@fAqAtL_@\\Wv@MnCgG|JM`A{@lAO|A_F|LkBfAeBnCw@b@{AnCc@nCaCxBqLnUGnAh@nCDvCWjFu" +
                "@nAWvE{@bB?fAqAj@Sx@EfCg@nA?vEwB`ETnAe@~@qDrB[p@eAx@a@UuA?]~@eAnA?~@cArBsAp@s@`CIlAaAdBQbBcAp@w@SMlAoB`CExB{A`C}ALk@\\g@fA_BlA{B~EoBbBsA?qC|AuA~@i@`AcD" +
                "jBQb@o@]Uj@{AGo@zBaBk@oA~@Eb@u@Fi@dDwAfCkA`Aa@jBuAlA_@xBe@Ne@UYL?Mg@x@",
        ),
        "BO" to listOf(
            "dea@lwfCqCE_CZiCvCWfCs@c@yCq@My@gCeDq@eDmAw@]b@SG{@cBkCgAoEqEsDmAa@oCoAwCiAy@iB`AqD?iAU_Ay@wB_HaAk@u@TgAnCqB`CRx@WtAn@nA?v@k@vAsBjB_^xK{@Dy@M}DaCyCq@e" +
                "@}AoBNiAgAWaAiA[?uAW]c@EqC~BsAzBmEnCcAlAiA?wAc@eEFw@aAm@oCy@[_GGg@[DaCsCEWaAuBqBiBmDqBp@wCEa@q@a@iEg@k@oHtAaB`Ce@TmETq@b@gBZmAUkDlDo@]FkBaBS_BgAaB]sLM" +
                "}CZ}HM}E\\cCGo@_AuAk@Dq@aBq@wA_F{Ak@w@dBa@?kBiCaBq@]c@{_Bxv@?_Fa@gCf@iEVaLdAsDAmAXeBe@gE`@}ApC~@nAE^Uy@cIeB}Ca@sB?cBkAeBWaCcAmAiEkB_DoCcCgA}AiCIcKzAoCJ" +
                "k@O_Ay@c@cCc@eAuAqCsBcBmFmC{AQwC]Uk@La@c@I_CZoCM]{@c@MuAq@}AgIcIkEaG}A_FiAc@o@cGB}CiA}C[aEaAaCMsBVc@a@SIc@l@sBiAeDRkDm@q@v@c@AUiBc@jAc@[yBlADIgAhA}AR{" +
                "AeA]e@_AaBq@gB{BHkBl@q@~C_AdAgA\\GlD`AnAD~McBdAh@pCj@`@fAf@ZpAb@XSrAp@^ZHp@z@[x@L`A[`CLvAcBxAGbEb@RoArAuAlDEb@]f@FtAlAlBSbC~Bn@?nAgAfAx@l@Ed@U~@}AvAp@d" +
                "@?jD_Av@y@SgAj@_AZOjBFLq@l@y@`@x@p@Mr@ZtBM~@uAmCc@Wk@~@?|@}ArCy@z@F|@Uf@_ApAb@b@?x@c@v@iGOs@\\{AjBk@bA_Ap@DBq@eAMMc@j@U~@Lj@i@dAoCF}Al@gAK?@c@\\k@tAEvBp" +
                "@`@G`@gAnBuAf@_AIaCH]|@SDUq@oACi@|AoC{@s@`@[@yBx@k@YcBf@aASw@_C}AW}A`@{HbCcE^uC~Ak@\\q@`@MbC_FGeD_AgAEq@a@M[_Ad@{BdC_Aj@TfAoAdCq@Z_AWs@rD_C\\oAl@Mt@y@Pc" +
                "@e@GKSCgAe@gAx@gAhAOhAkDBeDpAuA\\G\\uAH}AWq@Pi@k@_Dj@gAo@Ex@aADq@fEEbDsD`Ak@f@oA|A{An@oAfDgASeDNc@g@uAWaE~@uAT}AI}AeB_F~@aEIiEgAw@g@oCdBOf@c@d@{Fj@q@v@g" +
                "CdFmHj@sBp@c@~@oEbEk@~AoAl@ELc@lE~@t@|AZLxAFfAc@|CD|B_C^O~IkBR`A~@c@~@eBj@Sl[k@TFFhRxAkB|SwPjVoA`Vq@vAc@RiElBubBYuAmAy@BuANUbEM~@x@jBc@hATvEhEbCp@xHy@" +
                "zAZdBSz@c@lE]lAc@~FMx@c@f@gALuAt@gANaAtBuA`@cBx@q@x@{B`AuAj@aCBmAWeBVmAZ]j@SpFG~@c@t@uAvADzA_A`@FDv@tHsDlJkDj@oA@mATMh@?JrDTRzg@nLVcBtF[DjBRb@~h@zSt@M" +
                "|LeOvAfARp@OnAt@p@VnArAv@Rx@t@j@f@pBeEc@_C?oDj@cCGq@\\o`@bx@Vjx@hR`}A~@dMd@h@lTjGlEbBvW~P~C|Aj]G`hAlVGRiAb@{BpEaGh@SrBPfHGjf@HlA~AxB_BnCAtFJZrBb@`@x@dH" +
                "jBv@fAhJvChErDlHtAnC?~D~@VEMh@}AFYTiBGk@Za@`AkBp@]p@u@FsCy@eBjB}Ap@e@p@oAMsA|AeBy@a@?g@LaB|Au@xBMx@VfASnAiAfCqA|JHfZ]rFZp@\\xGy@pB{GbGWh@]zDgBZ_A`A{AzF" +
                "Hb@jIbBxDLt@THx@t@b@`@p@`CpNd@LSjBHp@lAfAbEb@hAj@|AGpArFjBhCDpBdFMlClD|E|ClC`UFnCQrHS`AiAx@MtA]TmEDqI_AoB~@mC\\kDzAiEc@qCvAeAk@k@F{Av@qDpEeJZwCj@uExBeA" +
                "LeNEwAZgS`L]ZK|CUj@[j@sAb@_G?o@O{CcDa@?{BfE{ApEkAtAsBfA{@Fu@UgA}CeEbB{CGM`Ac@x@e@Da@[eAuF@_CSU_C]}Ai@uDb@}@pBeC~C}@LoCwCuImFiAyBg@LiAfAuCvE{@zBsBfAiEj" +
                "FyAzDgEbBk@x@mAy@oASsFxB{@UcC~@aBTuFM_DtA}C?sAb@uAF}AlA}A\\sBaCuAM_@TLp@IlA_AvCy@x@VlAyBr@{ELyAp@uGpGiATyCD",
        ),
        "PE" to listOf(
            "dea@lwfCnFzFv@|APtAIrD`A`AtALhCy@fD[nBaAhA?fIdDrEvEZZ\\vCzA`EHdBSvEHbBTp@_Xp`@_Nh[qQb@eF~EiOjd@mP`PgFvW_T`g@_BpPyPpTmb@pdAcDLwB`Eu@gAsDfHoL`GwOpY{JdBwD" +
                "dH_Hj@wChEfBh@}NF_ClFqDiCtBoCmRoCkJnA_t@~b@_GMwHbM}EfAwAtFqCgA}TnCqHvEqKlSaGkBwMvCar@d_@{R|AaJvGyNtAyD~E_Dy@KxBvBEeCpBaBkBaUxKmIEwIfJwBgA{HdDk^z\\sAw@e" +
                "LdHgKx@{^jVq[dq@sOjTuJMyBcB~BkGmKkDuJvC}NrOsFq@cCwEmT`PuV{AsYkYiGyBuMaPu@oHiDuA`AuC~[iExFbI?hIhKi@Y{FtMvGrAiEaKgNfKcRoAaJlEuHvOcBjHgHdBaNmIcIkH?}FuLgG" +
                "wAwE|AwTsF}KgH{VaCf@yD`Ey@y@aCeFfAiVuSi[slAoXi`@eb@a^ug@uJvByBUmFqLhCwKgAiE~GcK|CqGtHfBaLmBgHwCaE`JwNmAwEzGgAx@gHrK}LxYmHd@}JdLyKe@eFpCmF|LwGfKfAfFoJa" +
                "BsD|AaCvPeDvGlDhLmOuBsKnBi@oDiCfFsOoAsKuDeFH}EaKsKrB[`AeKtDmAuBwAnFgA}EgWgCU\\eFhFkKtFsByAoClDmFKiErCF]kDtFuFiAqBdDwAtaAvi@~DgNaBgJlXsTx@Gp@T`BdBSlA}Bf" +
                "AOb@VnAnCbBkAp@Ir@iBxBwCMu@h@ETx@b@u@fAM~@R`AhAjBMTw@LMZNb@zAb@u@|A}A?GZLb@nAb@P\\]rD`AxB~AGXx@`Bp@hDnCiAfAh@F`@j@k@bBTp@t@j@Cb@iAp@|AtA{@x@@|AZZ~@?XTI" +
                "Zn@`Ao@p@HrDPx@hAb@I|Ad@zAi@En@x@Hh@u@fA\\nA]|Aj@Z\\vE~BnC|@jBMfAtBfA|D~GDdDf@TRtAVTlCZn@nADp@vAb@VbBhAnAXx@dBv@D`COnAbAtANnAIp@n@D`@rBXF`Bk@vCGrAx@tBTx" +
                "DnA|D]tDb@rBj@rGnE~@fAlKzDjCMjBeBbE[tDgAjDh@hCdBd@fAb@pGdF~GlEzH`B~@hAjBpCN|GzArF}C|Ci@f@RTb@DdDdA|C_@~CvDoAtCx@f@|A`@On@uAnGaG~@sBToAp@w@lAUlATf@~@Wb" +
                "BbCSdAgAhA_DvFgCrCFzBwAlDi@lB{DpAgAL_A^k@d@MfDLlC}Ax@mAj@}CxJuFdBaCrAw@fE]`BT`BrBjALj@jBzCbBjDvCFeXl@uFVc@O[Hk@hAiEH{F|A_C?aAfCMdCuAnBZlAUrAoCdD_AnAj@" +
                "lA?lAZBkq@y@eB\\mAmAkB]eB{CcBuBgHaBy@aAcByBuAs@eBkBqBgBmD}CuCe@}CZGf@Z`@?XNLb@\\OZj@dAU?rBhCk@lAuAfAc@vC~@Ij@j@x@bBZlgAFgCmDIi@bEaEn@}ANeBEcBo@sDsFaNPgH" +
                "z@sBL_AY_Hz_Byv@\\b@`Bp@jBhC`@?v@eBzAj@vA~E`Bp@Ep@tAj@n@~@bCF|E]|HL|C[rLL`B\\~AfA`BRGjBn@\\jDmDlATfB[p@c@lEUd@U`BaCnHuAf@j@`@hE`@p@vCDpBq@hBlDtBpBV`ArCDE" +
                "`Cf@Z~FFx@Zl@nCv@`AdEGvAb@hA?bAmAlEoCrA{BpC_Cb@DV\\?tAhAZV`AhAfAnBOd@|AxCp@|D`Cx@Lz@E~]yKrBkBj@wA?w@o@oAVuASy@pBaCfAoCt@U`Aj@vB~G~@x@hATpD?hBaAhAx@nAvC" +
                "`@nCrDlAnEpEjCfAz@bBRF\\c@lAv@p@dDfCdDLx@xCp@r@b@VgChCwC~B[pCD",
        ),
    ) }
}
